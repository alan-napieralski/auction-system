package auction.shared;

public class TokenInfo implements java.io.Serializable {
    public String token; // session token issued by the server
    public long expiryTime; // expiration time as a Unix timestamp
}
