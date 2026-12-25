package auction.client;

import auction.shared.*;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.rmi.registry.LocateRegistry;
import java.security.*;
import java.security.spec.X509EncodedKeySpec;
import java.util.UUID;

/** Scripted demo: a seller lists an item, a buyer bids on it, and the seller closes the auction. */
public class Client {

    /** A registered user with their own key pair. */
    private static class Session {
        private final Auction server;
        private final PublicKey serverKey;
        private final KeyPair keys;
        final int userID;

        Session(Auction server, PublicKey serverKey, String email) throws Exception {
            this.server = server;
            this.serverKey = serverKey;
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            this.keys = generator.generateKeyPair();
            this.userID = server.register(email, keys.getPublic());
        }

        /** Checks the server's identity, proves ours, and returns a fresh token. */
        String logIn() throws Exception {
            String ourChallenge = UUID.randomUUID().toString();
            ChallengeInfo challenge = server.challenge(userID, ourChallenge);

            Signature verifier = Signature.getInstance("SHA256withRSA");
            verifier.initVerify(serverKey);
            verifier.update(ourChallenge.getBytes());
            if (!verifier.verify(challenge.response)) {
                throw new SecurityException("The server failed to prove its identity");
            }

            Signature signer = Signature.getInstance("SHA256withRSA");
            signer.initSign(keys.getPrivate());
            signer.update(challenge.serverChallenge.getBytes());
            TokenInfo token = server.authenticate(userID, signer.sign());
            if (token == null) {
                throw new SecurityException("The server rejected our signature");
            }
            return token.token;
        }
    }

    private static PublicKey readServerKey() throws Exception {
        byte[] bytes = Files.readAllBytes(Paths.get("keys/server_public.key"));
        return KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(bytes));
    }

    public static void main(String[] args) throws Exception {
        Auction server = (Auction) LocateRegistry.getRegistry("localhost").lookup("Auction");
        PublicKey serverKey = readServerKey();

        // A new suffix each run, because an email stays tied to the key that registered it
        String run = UUID.randomUUID().toString().substring(0, 8);
        Session seller = new Session(server, serverKey, "seller-" + run + "@example.com");
        Session buyer = new Session(server, serverKey, "buyer-" + run + "@example.com");

        AuctionSaleItem item = new AuctionSaleItem();
        item.name = "mac mini m4";
        item.description = "best deal on the market";
        item.reservePrice = 500;

        String sellerToken = seller.logIn();
        int itemID = server.newAuction(seller.userID, item, sellerToken);
        System.out.println("Listed: " + item.name + " (reserve " + item.reservePrice + ")");

        boolean accepted = server.bid(buyer.userID, itemID, 600, buyer.logIn());
        System.out.println("Bid of 600 " + (accepted ? "accepted" : "rejected"));

        AuctionResult result = server.closeAuction(seller.userID, itemID, seller.logIn());
        System.out.println("Winner: " + result.winningEmail + " at " + result.winningPrice);
    }
}
