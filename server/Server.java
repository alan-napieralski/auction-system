import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.ArrayList;
import java.util.Base64;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;

public class Server implements Auction {

  private ArrayList<String> users = new ArrayList<>();
  private int auctionID = 0;
  private HashMap<Integer, HashMap<Integer, AuctionSaleItem>> auctions = new HashMap<>(); // first key == userID, second key == auctionID 
  private ArrayList<AuctionItem> auctionItems = new ArrayList<>();
  private static Map<String, TokenInfo> activeTokens = new HashMap<>();
    private static Map<String, String> clientChallenges = new HashMap<>();

  private String privateKeyPath = "../keys/server_private.key";
  private String publicKeyPath = "../keys/server_public.key";

  public Server() {

    String name = "Auction";

    // registering the server
    try {
      Auction stub = (Auction) UnicastRemoteObject.exportObject(this, 0);
      // registering the server and binding it to a stub
      Registry registry = LocateRegistry.getRegistry();
      registry.rebind(name, stub);
    } catch (Exception e) {
      System.err.println("ERROR: Could not access and/or connect to the server");
      e.printStackTrace();
      return;
    }

    System.out.println("Server ready");
  }

  public PrivateKey readPrivateKey() {
    try {
        // Read the raw binary content of the private key file
        byte[] keyBytes = Files.readAllBytes(Paths.get(privateKeyPath));

        // Generate the PrivateKey object from the decoded bytes (raw binary data)
        PKCS8EncodedKeySpec keySpec = new PKCS8EncodedKeySpec(keyBytes);
        KeyFactory keyFactory = KeyFactory.getInstance("RSA");
        return keyFactory.generatePrivate(keySpec);
    } catch (Exception e) {
        System.out.println("Error: Failed reading the private RSA key");
        e.printStackTrace();
    }

    return null;
}

  // Method to read the public RSA key from the .key file (raw binary format)
  public PublicKey readPublicKey() {
      try {
          // Read the raw binary content of the public key file
          byte[] keyBytes = Files.readAllBytes(Paths.get(publicKeyPath));

          // Generate the PublicKey object from the decoded bytes (raw binary data)
          X509EncodedKeySpec keySpec = new X509EncodedKeySpec(keyBytes);
          KeyFactory keyFactory = KeyFactory.getInstance("RSA");

          return keyFactory.generatePublic(keySpec);
      } catch (Exception e) {
          System.out.println("Error: Failed reading the public RSA key");
          e.printStackTrace();
      }

      return null;
  }
  
  // authentication methods
  public ChallengeInfo challenge(int userID, String clientChallenge) throws RemoteException {
    // read the private key
    PrivateKey privateKey = readPrivateKey();

    // sign challenge
    byte[] signedSignature = null;
    try {
      Signature signature = Signature.getInstance("SHA256withRSA");
      signature.initSign(privateKey);
      signature.update(clientChallenge.getBytes());
      signedSignature = signature.sign();
    } catch (Exception e) {
      System.out.println("Error: Failed to sign the client challenge");
      e.printStackTrace();
      return null;
    }

    clientChallenges.put(String.valueOf(userID), clientChallenge);

    ChallengeInfo challengeInfo = new ChallengeInfo();
    challengeInfo.serverChallenge = clientChallenge;
    challengeInfo.response = signedSignature;

    return challengeInfo;
  }

  public TokenInfo authenticate(int userID, byte signature[]) throws RemoteException {
    // read the public key
    PublicKey publicKey = readPublicKey();

    String storedChallenge = clientChallenges.get(String.valueOf(userID));
    if (storedChallenge == null) {
      System.out.println("The challenge has not been stored on the system");
      return null;  // Invalid challenge
    }

    // Verify the signature using the server's public key
    boolean verifiedSignature = false;
    try {
      Signature signatureInstance = Signature.getInstance("SHA256withRSA");
      signatureInstance.initVerify(publicKey);
      signatureInstance.update(storedChallenge.getBytes());
      verifiedSignature = signatureInstance.verify(signature);
  } catch (Exception e) {
      System.out.println("Error: Failed to verify the signature");
      e.printStackTrace();
      return null;
  }
    if (!verifiedSignature) {
      System.out.println("The signature has not been verified");
      return null;
    }

    // Invalidate previous tokens and issue a new one
    activeTokens.remove(String.valueOf(userID));

    TokenInfo tokenInfo = new TokenInfo();
    tokenInfo.token = UUID.randomUUID().toString();
    tokenInfo.expiryTime = System.currentTimeMillis() + 10000;  // current time + 10 seconds

    activeTokens.put(String.valueOf(userID), tokenInfo);
    return tokenInfo;
  }

  // also works like a log in and returns the id of the user logged in
  public int register(String email, PublicKey pkey) throws RemoteException {
    // check if the user have already been registered
    if (users.contains(email)) {
      System.out.println("The user have already been registered");

      return users.indexOf(email);
    }

    // add the user
    if (users.add(email)) {
      return users.indexOf(email);
    }

    System.out.println("Error: Failed to register a user");
    return -1;
  }

  public AuctionItem getSpec(int userID, int itemID, String token) throws RemoteException {
    for (AuctionItem item : auctionItems) {
      if (item.itemID == itemID) {
        return item;
      }
    }

    System.out.println("Error: Failed to find the item");

    return null;
  }

  public int newAuction(int userID, AuctionSaleItem item, String token) throws RemoteException {
    auctionID++;
    HashMap<Integer, AuctionSaleItem> userAuctions = auctions.get(userID);

    if (userAuctions == null) {
      System.out.println("The user does not have any more auctions");
      userAuctions = new HashMap<Integer, AuctionSaleItem>();
      auctions.put(userID, userAuctions);
    }
    userAuctions.put(auctionID, item);

    // constructing the auction item object
    AuctionItem auctionItem = new AuctionItem();
    auctionItem.itemID = auctionID;
    auctionItem.name = item.name;
    auctionItem.description = item.description;
    auctionItem.highestBid = 0;

    auctionItems.add(auctionItem);

    System.out.println("AuctionID: " + auctionID);

    return auctionID;
  }

  public AuctionItem[] listItems(int userID, String token) throws RemoteException {
    AuctionItem[] newArr = new AuctionItem[auctionItems.size()];
    int index = 0;
    for (AuctionItem item : auctionItems) {
      newArr[index] = item;
    }

    return newArr;
  }

  public AuctionResult closeAuction(int userID, int itemID, String token) throws RemoteException {
    AuctionResult res = new AuctionResult();
    res.winningEmail = null;
    res.winningPrice = -1;

    HashMap<Integer, AuctionSaleItem> auction = auctions.get(userID);
    AuctionSaleItem item = auction.get(itemID);

    res.winningEmail = users.get(userID);


    for (AuctionItem obj : auctionItems) {
      System.out.println("Object: " + obj.name + " exists.");
    }
    System.out.println("");

    // find the highest bid of that item
    int index = 0;
    for (AuctionItem obj : auctionItems) {
      if (obj.itemID == itemID) {
        res.winningPrice = obj.highestBid;
        // remove the item from the list
        auctionItems.remove(index);
        break;
      }
      index++;
    }

    for (AuctionItem obj : auctionItems) {
      System.out.println("Object: " + obj.name + " exists.");
    }
    System.out.println("");

    if (res.winningPrice == -1 || res.winningEmail == null) {
      System.out.println("Error: Could not resolve the winning item of the Auction");
      return null;
    }

    // remove the auction
    AuctionSaleItem removedItem = auctions.get(userID).remove(itemID);



    System.out.println(removedItem.name + " has been removed.");

    System.out.println("The auction for item: " + item.name + " has been closed.");
    System.out.println("The winner is: " + res.winningEmail);

    return res;
  }

  public boolean bid(int userID, int itemID, int price, String token) throws RemoteException {
    HashMap<Integer, AuctionSaleItem> userAuctions = auctions.get(userID);

    if (userAuctions == null) {
      System.out.println("Error: the user with that ID: " + userID + ", doesn't have any auctions");
    }


    AuctionSaleItem item = userAuctions.get(itemID);
    AuctionItem auctionItem = null;
    for (AuctionItem obj : auctionItems) {
      if (obj.itemID == itemID) {
        auctionItem = obj;
        break;
      }
    }

    if (auctionItem == null) {
      System.out.println("Error: Could not find the auction item. Try again.");
      return false;
    } 

    if (price > item.reservePrice && price > auctionItem.highestBid) {
      auctionItem.highestBid = price;
      System.err.println("The bid has been updated to £" + price);
      return true;
    }

    System.out.println("The bid is not big enough for this item");
    return false;
  }


  public static void main(String[] args) {
    Server server = new Server();
  }
}
