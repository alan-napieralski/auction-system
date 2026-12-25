import auction.server.Server;
import auction.shared.*;
import java.nio.file.*;
import java.security.*;
import java.util.UUID;

/** Exercises the server directly, without a registry. Run from the repository root. */
public class AuctionTest {

    private static int passed = 0;

    private static void check(boolean condition, String what) {
        if (!condition) throw new AssertionError(what);
        passed++;
    }

    private static byte[] sign(PrivateKey key, String text) throws Exception {
        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initSign(key);
        signature.update(text.getBytes());
        return signature.sign();
    }

    private static String logIn(Server server, int id, KeyPair keys) throws Exception {
        ChallengeInfo challenge = server.challenge(id, UUID.randomUUID().toString());
        return server.authenticate(id, sign(keys.getPrivate(), challenge.serverChallenge)).token;
    }

    public static void main(String[] args) throws Exception {
        Path state = Files.createTempDirectory("auction").resolve("state.ser");
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair a = generator.generateKeyPair(), b = generator.generateKeyPair();

        Server server = new Server(state);
        int seller = server.register("seller@example.com", a.getPublic());
        int buyer = server.register("buyer@example.com", b.getPublic());
        check(server.register("seller@example.com", b.getPublic()) == -1, "email cannot be taken over");

        ChallengeInfo challenge = server.challenge(seller, "x");
        check(server.authenticate(seller, sign(b.getPrivate(), challenge.serverChallenge)) == null, "wrong key rejected");
        check(server.authenticate(seller, sign(a.getPrivate(), challenge.serverChallenge)) == null, "challenge is single use");
        check(server.authenticate(seller, challenge.response) == null, "server signature cannot be replayed");

        String sellerToken = logIn(server, seller, a);
        String buyerToken = logIn(server, buyer, b);
        AuctionSaleItem sale = new AuctionSaleItem();
        sale.name = "first";
        sale.reservePrice = 500;
        check(server.newAuction(seller, sale, "bad") == -1, "bad token cannot list");
        check(server.newAuction(seller, sale, buyerToken) == -1, "another user's token cannot list");
        int first = server.newAuction(seller, sale, sellerToken);
        sale.name = "second";
        int second = server.newAuction(seller, sale, sellerToken);

        AuctionItem[] items = server.listItems(buyer, buyerToken);
        check(items.length == 2 && items[0].itemID == first && items[1].itemID == second, "all items listed");
        check(!server.bid(seller, first, 600, sellerToken), "seller cannot bid");
        check(!server.bid(buyer, first, 500, buyerToken), "bid must beat reserve");
        check(!server.bid(buyer, 99, 600, buyerToken), "unknown item rejected");
        check(server.bid(buyer, first, 600, buyerToken), "valid bid accepted");
        check(!server.bid(buyer, first, 600, buyerToken), "bid must beat highest");
        check(server.closeAuction(buyer, first, buyerToken) == null, "only the seller can close");

        Server restarted = new Server(state);
        check(restarted.listItems(buyer, buyerToken) == null, "tokens do not survive a restart");
        sellerToken = logIn(restarted, seller, a);
        AuctionResult result = restarted.closeAuction(seller, first, sellerToken);
        check(result.winningEmail.equals("buyer@example.com") && result.winningPrice == 600, "state persisted, bidder wins");
        result = restarted.closeAuction(seller, second, sellerToken);
        check(result.winningEmail == null && result.winningPrice == 0, "no bids, no winner");

        Thread.sleep(10_100);
        check(restarted.listItems(seller, sellerToken) == null, "tokens expire");

        System.out.println("All " + passed + " checks passed");
    }
}
