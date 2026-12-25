# Secure Auction

A client-server auction system written in Java, using **Java RMI** for remote calls and **RSA signatures** for a challenge-response login flow. Built as university coursework in distributed systems.

## What it does

The client talks to a remote `Auction` interface to:

- register with an email address
- run a challenge-response exchange and receive a short-lived session token
- list an item for sale with a reserve price
- place a bid above the reserve and the current highest bid
- list items and close an auction

`Client.java` is a scripted demo that walks through this flow once.

## Project layout

| Path | Contents |
|------|----------|
| `server/Auction.java` | The RMI interface |
| `server/Server.java` | Auction logic and authentication |
| `server/RSAKeyGen.java` | Generates the 2048-bit RSA key pair |
| `client/Client.java` | Demo client |
| `keys/` | Demo keys for running locally. Not for real use |

## Running it

Requires a JDK (tested with Java 21).

Start the registry and server:

```bash
cd server
javac *.java
rmiregistry &
sleep 2
java Server
```

In a second terminal, from the repository root:

```bash
cd client
javac -cp ../server -d . Client.java
java Client
```

The client prints a "Failed reading the public rsa key" stack trace and then carries on: it expects a PEM file, the key is stored as raw bytes, and the server does not use the client's key.

## Known limitations

This is a learning project and is not secure enough for real use.

- **Login does not prove who the client is.** The server signs the client's challenge with its own private key, then verifies that same signature when the client sends it back.
- **Session tokens are issued but never checked** by the auction operations.
- **Only the seller can bid on their own item**, because `bid` looks the item up under the caller's ID.
- `listItems` returns only one item correctly when several are listed.
- All data is held in memory and lost when the server stops.

## What I would do next

- Have the server challenge the client and verify it against the client's registered public key
- Validate the token and its expiry on every call
- Separate seller and bidder records, and report the winning bidder
- Add tests and a build tool

## Licence

MIT. See [LICENSE](LICENSE).
