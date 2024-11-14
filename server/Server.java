import java.util.HashMap;
import java.util.ArrayList;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;

public class Server implements Auction {

  private ArrayList<String> users = new ArrayList<>();
  private int auctionID = 0;
  private HashMap<Integer, HashMap<Integer, AuctionSaleItem>> auctions = new HashMap<>(); // first key == userID, second key == auctionID 
  private ArrayList<AuctionItem> auctionItems = new ArrayList<>();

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

  // also works like a log in and returns the id of the user logged in
  public int register(String email) throws RemoteException {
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

  public AuctionItem getSpec(int itemID) throws RemoteException {
    for (AuctionItem item : auctionItems) {
      if (item.itemID == itemID) {
        return item;
      }
    }

    System.out.println("Error: Failed to find the item");

    return null;
  }

  public int newAuction(int userID, AuctionSaleItem item) throws RemoteException {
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

  public AuctionItem[] listItems() throws RemoteException {
    AuctionItem[] newArr = new AuctionItem[auctionItems.size()];
    int index = 0;
    for (AuctionItem item : auctionItems) {
      newArr[index] = item;
    }

    return newArr;
  }

  public AuctionResult closeAuction(int userID, int itemID) throws RemoteException {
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

  public boolean bid(int userID, int itemID, int price) throws RemoteException {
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
