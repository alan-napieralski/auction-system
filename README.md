# Secure Auction

A client-server auction system written in Java, using **Java RMI** for remote calls and **RSA signatures** for a challenge-response login flow. Built as university coursework in distributed systems.

## What it does

The client talks to a remote `Auction` interface to:

- register with an email address and an RSA public key
- log in with mutual challenge-response: each side proves it holds its private key
- receive a session token that expires after 10 seconds and is checked on every auction call
- list an item for sale with a reserve price
- place a bid above the reserve and the current highest bid (sellers cannot bid on their own items)
- list items, and close an auction as its seller, naming the winning bidder

Users and open auctions are saved to disk, so they survive a server restart. `Client.java` is a scripted demo in which a seller lists an item, a buyer bids and the seller closes the auction.

## Project layout

```
src/auction/
  shared/    the RMI interface and the objects sent between client and server
  server/    auction logic, authentication and the RSA key generator
  client/    scripted demo client
tests/       checks for authentication, bidding and persistence
keys/        demo keys for running locally, not for real use
```

## Running it

Requires a JDK (tested with Java 21). Run these from the repository root.

Build:

```bash
javac -d out src/auction/*/*.java tests/AuctionTest.java
```

Start the server:

```bash
java -cp out auction.server.Server
```

In a second terminal, run the demo client:

```bash
java -cp out auction.client.Client
```

Run the tests (about 15 seconds, as one check waits for a token to expire):

```bash
java -cp out AuctionTest
```

## Licence

MIT. See [LICENSE](LICENSE).
