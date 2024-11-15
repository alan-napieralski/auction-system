import java.nio.file.Files;
import java.nio.file.Paths;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

public class Client {

    // printing the result back to the client
    public static void printAuctionItem(AuctionItem item) {
        System.out.println("ID: " + item.itemID);
        System.out.println("Name: " + item.name);
        System.out.println("Description: " + item.description);
        System.out.println("Highest Bid: " + item.highestBid);
    }

    public static PublicKey readPublicKey() {
        try {
      // Read the PEM file content
      String keyContent = new String(Files.readAllBytes(Paths.get("../keys/server_public.key")));

      // Remove PEM headers and footers, and base64 decode the content
      String publicKeyPEM = keyContent.replace("-----BEGIN PUBLIC KEY-----", "")
                                      .replace("-----END PUBLIC KEY-----", "")
                                      .replaceAll("\\s+", "");
      byte[] encoded = Base64.getDecoder().decode(publicKeyPEM);

      // Generate the PublicKey object from the decoded bytes
      X509EncodedKeySpec keySpec = new X509EncodedKeySpec(encoded);
      KeyFactory keyFactory = KeyFactory.getInstance("RSA");

      return keyFactory.generatePublic(keySpec);
        } catch (Exception e) {
        System.out.println("Error: Failed reading the public rsa key");
        e.printStackTrace();
        }

        return null;
  }
    

    public static void main(String[] args) {
        // looking up and connectin to the server
        Auction server = null;
        try {
            String name = "Auction";
            Registry registry = LocateRegistry.getRegistry("localhost");
            server = (Auction) registry.lookup(name);
        } catch (Exception e) {
            System.out.println("boom");
        }

        // guard if statement to make sure the server has been found
        if (server == null) {
            System.out.println("ERROR: There have been problems looking up the server");
            return;
        }

        // make an item
        AuctionSaleItem item = new AuctionSaleItem();
        item.name = "mac mini m4";
        item.description = "best deal on the market";
        item.reservePrice = 500;

        // log in and authenticate
        int userID = -1;
        TokenInfo tokenInfo = null;
        try {
            userID = server.register("email@email.com", readPublicKey());
            ChallengeInfo challenge = server.challenge(userID, "randomString");
            tokenInfo = server.authenticate(userID, challenge.response);
        } catch (Exception e) {
            System.out.println("Error: Failed to authenticate the user");
            e.printStackTrace();
            return;
        }


        String token = tokenInfo.token;
        try {
            if (userID == -1) {
                System.out.println("Error: Failed to get the userID");
            }

            int itemID = server.newAuction(userID, item, token);
            System.out.println("New Item has been added: " + item.name);

            AuctionItem[] itemList = server.listItems(userID, token);
            server.bid(userID, itemID, 600, token);
            itemList = server.listItems(userID, token);
            for (AuctionItem obj : itemList) {
                if (obj != null)
                    printAuctionItem(obj);
            }
            server.closeAuction(userID, itemID, token);
            for (AuctionItem obj : itemList) {
                if (obj != null)
                    printAuctionItem(obj);
            }
        } catch (RemoteException e) {
            System.out.println("Error: something failed");
        }
        
    }
}
