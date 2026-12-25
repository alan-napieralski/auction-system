package auction.shared;

public class ChallengeInfo implements java.io.Serializable {
    public byte response[]; // server’s response (signature) to client’s challenge
    public String serverChallenge; // server’s challenge to the client
}
