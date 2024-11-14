import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

public class Client {

    // printing the result back to the client
    public static void printAuctionItem(AuctionItem item) {
        System.out.println("ID: " + item.itemID);
        System.out.println("Name: " + item.name);
        System.out.println("Description: " + item.description);
        System.out.println("Highest Bid: " + item.highestBid);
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

        try {
            int userID = server.register("email@email.com");
            int itemID = server.newAuction(userID, item);
            System.out.println("New Item has been added: " + item.name);

            System.out.println("UserID: " + userID);
            System.out.println("ItemID: " + itemID);

            AuctionItem[] itemList = server.listItems();
            server.bid(userID, itemID, 600);
            itemList = server.listItems();
            for (AuctionItem obj : itemList) {
                if (obj != null)
                    printAuctionItem(obj);
            }
            server.closeAuction(userID, itemID);
            for (AuctionItem obj : itemList) {
                if (obj != null)
                    printAuctionItem(obj);
            }
        } catch (RemoteException e) {
            System.out.println("Error: something failed");
        }
        
    }
}
