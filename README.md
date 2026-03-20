# Hash-Chained WebSocket Messaging Protocol

## Overview

This protocol is a privacy-focused, hash-driven messaging design built on top of WebSocket connections. It is designed to deliver messages between users without exposing identity metadata, while still supporting reliable delivery, efficient storage, and chained verification of message order.

At a high level, the protocol uses:

- **WebSocket connections** for real-time transport
- **SHA-256** for hash generation and hash chaining
- **AES-256** for message confidentiality
- **RSA-4096** for session creation only
- **Hash-based storage and routing** to keep sender/receiver metadata hidden

The central idea is simple: users do not communicate using plain identifiers. Instead, they communicate through hashes. The server routes and stores messages using these hashes, so the system can deliver messages while keeping identities non-exposable.

---

## Core Goals

This protocol is built to achieve four main goals:

1. **Privacy**
   - User IDs are non-exposable.
   - Sender and receiver identities are never revealed in plain form.
   - Even when a new session is created, the protocol does not expose the real user identity.

2. **Integrity**
   - Hash chaining ensures message order and consistency.
   - SHA-256 provides deterministic hash generation.

3. **Confidentiality**
   - AES-256 protects message contents.
   - RSA-4096 is used only during session creation, typically for secure key exchange or bootstrapping.

4. **Efficiency**
   - Messages are stored using a hash-based partition system.
   - The server can locate messages using the target hash instead of scanning all stored messages.

---

## Cryptographic Stack

### AES-256
AES-256 is used to protect the actual message payload. This means even if a message is intercepted or stored temporarily, the content stays encrypted.

In simple terms:
- The message is turned into unreadable ciphertext before transport or storage.
- Only a user with the correct session key can decrypt it.

### RSA-4096
RSA-4096 is used for session creation only.

In this design, RSA-4096 is not the main message encryption method. It is used to securely establish or bootstrap a session, after which the protocol relies on symmetric encryption for normal message flow.

Why this matters:
- RSA is computationally heavier than AES.
- Using RSA only for session setup keeps the protocol secure without making everyday messaging slow.

### SHA-256
SHA-256 is used for hash generation and hash chaining.

It helps with:
- Producing fixed-size hashes
- Deriving the next hash from the previous hash
- Creating deterministic identifiers that are hard to guess
- Supporting the hash-based routing and storage logic

---

## Hash Chaining

Hash chaining is one of the most important parts of the protocol.

A hash chain is a sequence where each new hash is generated from the previous hash. So instead of using random identifiers every time, the protocol can generate a linked sequence of hashes:

- `H0`
- `H1 = SHA-256(H0 + key/context)`
- `H2 = SHA-256(H1 + key/context)`
- `H3 = SHA-256(H2 + key/context)`

This creates a chain that is:
- **Deterministic**
- **Linked**
- **Hard to predict without the key**
- **Useful for sequencing and message continuity**

### Why hash chaining is useful
Hash chaining gives the protocol several benefits:

- It helps the client know what the next valid hash should be.
- It supports ordered message progression.
- It makes skipped-message recovery possible.
- It prevents easy replay or guessing of future identifiers.
- It avoids exposing plain user IDs or readable session markers.

---

## How the Protocol Works, Simply

The protocol can be understood like this:

1. User A opens a WebSocket connection using a client ID that is a hash.
2. User A sends a message tagged with a specific hash, such as `H0`.
3. The server stores that message under hash-based partitions.
4. User B opens a WebSocket connection using the matching hash `H0`.
5. The server checks whether a connection exists for that hash.
6. If it exists, the server delivers the stored message to the matching connection.
7. After acknowledgment, the message is removed from storage.

This means the server never needs to know the real user identity. It only needs to match hashes.

---

## Connection Roles

### Sending Connection
A sending connection is created by the sender using a random hash-based client ID.

This connection:
- Pushes messages tagged with a target hash
- Does not expose the sender’s true identity
- Acts as the source of a message in the protocol flow

### Receiving Connection
A receiving connection is created by the recipient using the hash that matches the message route, such as `H0`.

This connection:
- Waits for the matching message
- Receives messages destined for that hash
- Does not expose the receiver’s true identity

---

## Server-Side Mechanism

The server keeps a dictionary of active connections keyed by hash.

When a message arrives:
- The server reads the message hash
- Stores the payload in hash-based partitions
- Waits until a corresponding receiving connection appears
- Sends the message to the connection that matches the hash
- Waits for acknowledgment
- Closes and removes the connection when delivery completes

This design makes routing very direct:
- hash in = hash route
- hash out = matching connection

The server does not need to store or reveal plain sender/receiver IDs.

---

## Metadata Protection

This protocol protects metadata in several ways.

### 1. User IDs are non-exposable
The protocol does not use user IDs as visible routing values. The real identity is not placed into the transport layer or storage path in readable form.

### 2. New sessions do not reveal identity
Even when a new session is created, the session bootstrap process does not expose the real user ID. The protocol only works with hashed or derived identifiers.

### 3. Hash-based routing hides relationships
Because routing is based on hashes, an outside observer cannot easily tell:
- who sent the message
- who received it
- whether two connections belong to the same person
- which message belongs to which real-world identity

### 4. Storage does not depend on identity
Messages are stored and retrieved by hash, not by human-readable user data.

This is what makes the system metadata-resistant rather than just content-encrypted.

---

## Efficient Hash-Based Message Storage

The server uses a hash-based partitioning model for message storage.

### Storage idea
Instead of placing messages into one global queue, the system:
- Converts the target hash into a list of partition indices
- Tries each partition until it finds a free slot
- Stores the message together with its hash and related IDs

### Retrieval idea
To retrieve a message:
- The server regenerates the same partition list from the hash
- Searches those partitions
- Returns the first matching entry
- Clears the slot after delivery

### Why this is efficient
This approach is useful because:
- retrieval is hash-driven
- there is no need to scan unrelated messages
- the storage model is suitable for unknown sender/receiver cases
- message lookup remains organized even with many concurrent messages

---

## Technical Flow of the Server

The server implementation is based on FastAPI and asyncio.

### Main components
- `connections`: active WebSocket connections indexed by hash
- `connectionEvents`: asyncio events used to wake delivery tasks
- `messageIds`: a set used to avoid duplicate processing
- `disk_arr`: partitioned in-memory message storage
- `sendStatusBuffer`: delivery state tracking

### Message lifecycle
1. A WebSocket connection is accepted.
2. The connection is stored using `client_id_hash`.
3. The server receives a JSON payload containing:
   - `hash`
   - `message`
   - `messageId`
   - optional `messageIdCli`
4. The server acknowledges receipt.
5. The message is stored using the hash-based storage engine.
6. A background task waits for a matching receiver connection.
7. When the receiver connects, the server sends the message.
8. Once acknowledgment is received, the message is cleaned up.

---

## Client-Side Hash Chain Engine

The client-side hash engine maintains hash progression for both self and non-self states.

### Self hash handling
For self-managed outgoing flow:
- the current hash is returned
- the chain advances to the next hash
- the next hash is generated from the previous hash and the session key

### Non-self hash handling
For incoming or externally tracked flow:
- the client maintains ordered hash records
- skipped hashes can be buffered
- missing hashes can be restored or advanced
- the chain remains synchronized with server-side delivery

### Why this matters
This lets the client:
- track message order
- recover from skipped states
- keep the chain consistent
- support secure routing without exposing identity

---

## Security Significance

A protocol like this is significant because it changes what the server must know.

Traditional systems often require:
- readable user IDs
- direct sender/receiver mapping
- stored metadata that can reveal relationships

This protocol reduces that exposure by using hashes as the primary routing primitive.

### Practical significance
- Better privacy for users
- Less visible metadata
- Stronger session abstraction
- Safer message routing
- Better design for anonymous or pseudonymous communication

It is especially useful when the goal is not only to encrypt message content, but also to conceal communication patterns.

---

## Simple Summary

In one sentence:

This protocol sends encrypted messages through WebSockets using hash-based routing, hash chaining, and partitioned storage so that sender and receiver identities remain hidden and the server can still deliver messages efficiently.

---

## Implementation Notes

The current implementation demonstrates:
- WebSocket-based real-time delivery
- hash-keyed connection mapping
- hash-driven storage partitions
- delivery confirmation
- retry-aware message sending
- cleanup after successful delivery

The design can be extended further with:
- persistent disk-backed storage
- stronger replay protection
- authenticated session negotiation
- formal message versioning
- audit-friendly logging without identity exposure

---

## Conclusion

This protocol combines:
- **SHA-256 hash chaining**
- **AES-256 message encryption**
- **RSA-4096 session creation**
- **hash-based message storage**
- **WebSocket real-time transport**

Together, these choices create a system that is not only secure, but also practical and efficient. Its main strength is that it protects metadata as seriously as it protects message content, while still allowing reliable delivery through a structured hash-routing mechanism.
