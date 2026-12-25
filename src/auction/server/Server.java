package auction.server;

import auction.shared.*;
import java.io.*;
import java.nio.file.*;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.security.*;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.*;

/** Auction server. RMI calls arrive on several threads, so every remote method is synchronized. */
public class Server implements Auction {

  private static final long TOKEN_LIFETIME_MS = 10_000;
  private static final Path PRIVATE_KEY_PATH = Paths.get("keys/server_private.key");

  /** Everything that survives a restart. Tokens and challenges deliberately do not. */
  private static class State implements Serializable {
    private static final long serialVersionUID = 1L;
    final List<User> users = new ArrayList<>(); // a user's ID is their index
    final Map<Integer, Listing> listings = new LinkedHashMap<>();
    int lastItemID = 0;
  }

  private static class User implements Serializable {
    private static final long serialVersionUID = 1L;
    final String email;
    final PublicKey publicKey;

    User(String email, PublicKey publicKey) {
      this.email = email;
      this.publicKey = publicKey;
    }
  }

  private static class Listing implements Serializable {
    private static final long serialVersionUID = 1L;
    final int sellerID;
    final int reservePrice;
    final AuctionItem item;
    int highestBidderID = -1;

    Listing(int sellerID, int reservePrice, AuctionItem item) {
      this.sellerID = sellerID;
      this.reservePrice = reservePrice;
      this.item = item;
    }
  }

  private final Path statePath;
  private final PrivateKey privateKey;
  private final State state;
  private final SecureRandom random = new SecureRandom();
  private final Map<Integer, String> pendingChallenges = new HashMap<>();
  private final Map<Integer, TokenInfo> activeTokens = new HashMap<>();

  public Server(Path statePath) throws IOException, GeneralSecurityException, ClassNotFoundException {
    this.statePath = statePath;
    byte[] keyBytes = Files.readAllBytes(PRIVATE_KEY_PATH);
    this.privateKey = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(keyBytes));
    this.state = load(statePath);
  }

  private static State load(Path path) throws IOException, ClassNotFoundException {
    if (!Files.exists(path)) {
      return new State();
    }
    try (ObjectInputStream in = new ObjectInputStream(Files.newInputStream(path))) {
      return (State) in.readObject();
    }
  }

  /** Writes to a temporary file first so a crash cannot leave half a state file. */
  private void save() throws RemoteException {
    try {
      Path temp = Paths.get(statePath + ".tmp");
      try (ObjectOutputStream out = new ObjectOutputStream(Files.newOutputStream(temp))) {
        out.writeObject(state);
      }
      Files.move(temp, statePath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    } catch (IOException e) {
      throw new RemoteException("Could not save the auction state", e);
    }
  }

  /** Returns the new user's ID, or -1 if the email is already taken by a different key. */
  public synchronized int register(String email, PublicKey publicKey) throws RemoteException {
    if (email == null || publicKey == null) {
      return -1;
    }
    for (int id = 0; id < state.users.size(); id++) {
      User user = state.users.get(id);
      if (user.email.equals(email)) {
        return user.publicKey.equals(publicKey) ? id : -1;
      }
    }
    state.users.add(new User(email, publicKey));
    save();
    return state.users.size() - 1;
  }

  /** Proves the server's identity and asks the client to prove theirs. */
  public synchronized ChallengeInfo challenge(int userID, String clientChallenge) throws RemoteException {
    if (!isUser(userID) || clientChallenge == null) {
      return null;
    }
    ChallengeInfo info = new ChallengeInfo();
    try {
      Signature signature = Signature.getInstance("SHA256withRSA");
      signature.initSign(privateKey);
      signature.update(clientChallenge.getBytes());
      info.response = signature.sign();
    } catch (GeneralSecurityException e) {
      throw new RemoteException("Could not sign the challenge", e);
    }
    info.serverChallenge = new UUID(random.nextLong(), random.nextLong()).toString();
    pendingChallenges.put(userID, info.serverChallenge);
    return info;
  }

  /** Issues a token if the signature matches the user's registered key. */
  public synchronized TokenInfo authenticate(int userID, byte[] signed) throws RemoteException {
    String challenge = pendingChallenges.remove(userID); // each challenge works once
    if (challenge == null || signed == null) {
      return null;
    }
    try {
      Signature signature = Signature.getInstance("SHA256withRSA");
      signature.initVerify(state.users.get(userID).publicKey);
      signature.update(challenge.getBytes());
      if (!signature.verify(signed)) {
        return null;
      }
    } catch (GeneralSecurityException e) {
      return null;
    }
    TokenInfo token = new TokenInfo();
    token.token = UUID.randomUUID().toString();
    token.expiryTime = System.currentTimeMillis() + TOKEN_LIFETIME_MS;
    activeTokens.put(userID, token);
    return token;
  }

  private boolean isUser(int userID) {
    return userID >= 0 && userID < state.users.size();
  }

  private boolean isAuthorised(int userID, String token) {
    TokenInfo active = activeTokens.get(userID);
    return active != null && active.token.equals(token) && System.currentTimeMillis() < active.expiryTime;
  }

  public synchronized AuctionItem getSpec(int userID, int itemID, String token) throws RemoteException {
    Listing listing = state.listings.get(itemID);
    return isAuthorised(userID, token) && listing != null ? listing.item : null;
  }

  public synchronized int newAuction(int userID, AuctionSaleItem sale, String token) throws RemoteException {
    if (!isAuthorised(userID, token) || sale == null || sale.reservePrice < 0) {
      return -1;
    }
    AuctionItem item = new AuctionItem();
    item.itemID = ++state.lastItemID;
    item.name = sale.name;
    item.description = sale.description;
    item.highestBid = 0;
    state.listings.put(item.itemID, new Listing(userID, sale.reservePrice, item));
    save();
    return item.itemID;
  }

  public synchronized AuctionItem[] listItems(int userID, String token) throws RemoteException {
    if (!isAuthorised(userID, token)) {
      return null;
    }
    return state.listings.values().stream().map(listing -> listing.item).toArray(AuctionItem[]::new);
  }

  /** A bid must beat both the reserve price and the current highest bid. Sellers cannot bid. */
  public synchronized boolean bid(int userID, int itemID, int price, String token) throws RemoteException {
    Listing listing = state.listings.get(itemID);
    if (!isAuthorised(userID, token) || listing == null || listing.sellerID == userID
        || price <= listing.reservePrice || price <= listing.item.highestBid) {
      return false;
    }
    listing.item.highestBid = price;
    listing.highestBidderID = userID;
    save();
    return true;
  }

  /** Only the seller can close. With no valid bid, the winning email is null and the price is 0. */
  public synchronized AuctionResult closeAuction(int userID, int itemID, String token) throws RemoteException {
    Listing listing = state.listings.get(itemID);
    if (!isAuthorised(userID, token) || listing == null || listing.sellerID != userID) {
      return null;
    }
    AuctionResult result = new AuctionResult();
    result.winningEmail = listing.highestBidderID < 0 ? null : state.users.get(listing.highestBidderID).email;
    result.winningPrice = listing.item.highestBid;
    state.listings.remove(itemID);
    save();
    return result;
  }

  public static void main(String[] args) throws Exception {
    Server server = new Server(Paths.get("auction-state.ser"));
    Auction stub = (Auction) UnicastRemoteObject.exportObject(server, 0);
    LocateRegistry.createRegistry(Registry.REGISTRY_PORT).rebind("Auction", stub);
    System.out.println("Server ready");
  }
}
