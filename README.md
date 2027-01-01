# CartService

Spring Boot 4.1.4 service on 127.0.0.1:9003. The service can review a cart, add products,
set quantities, remove items and clear the cart in MongoDB. No HTTP routes
are registered for carts. Redis, Kafka and Kong are not required.

A cart holds up to 100 distinct products. Adding an existing product increases
its quantity up to 99, even if all 100 slots are occupied. An update sets the
quantity directly. Remove the item instead of setting its quantity to zero.
Clearing a cart keeps its document and request history.

## MongoDB setup

The default Maven build uses a mock MongoDB client. To run the application,
use an authenticated standalone MongoDB instance. Keep it on loopback locally.
Create a dedicated user with readWrite access to cart_service only. For example,
in mongosh as an authorized user administrator:

```javascript
use cart_service
db.createUser({user: "cart_app", pwd: passwordPrompt(), roles: ["readWrite"]})
```

Copy .env.example to .env in the project root and replace REPLACE_ME with
the URI-encoded password, or supply MONGODB_URI in the process environment.
Use a private TLS connection for a remote deployment. Do not commit credentials.

Each carts document uses the owner's UUID string as its _id. Items and processed
request history live in the same document. Spring Data manages the version
during saves. Catalog checks, pricing, retries and idempotency follow later.

## Build and run on Windows

Install JDK 17, set JAVA_HOME to the JDK directory and open PowerShell in
the repository root. The Maven Wrapper downloads Maven 3.9.11 and dependencies
on first use.

```powershell
.\mvnw.cmd --version
.\mvnw.cmd clean package
java -jar .\target\CartService-0.0.1-SNAPSHOT.jar
```

Confirm the wrapper reports Java 17. The build runs service, DTO and mapping tests.
In IntelliJ, open pom.xml as a Maven project, select JDK 17 and run
CartServiceApplication with the repository root as the working directory.
Use either the JAR or IntelliJ, one instance per port.

In a second terminal check the response.

```powershell
curl.exe -i http://127.0.0.1:9003/cart
```

Expect HTTP 404 because there is no cart controller yet. A connection error
means the server is unreachable. Stop the application with Ctrl+C.

On macOS or Linux use `./mvnw clean package` and
`java -jar target/CartService-0.0.1-SNAPSHOT.jar`.

## Local configuration

To test a different port in PowerShell, run the
following after stopping the first instance.

```powershell
$env:SERVER_PORT = '19003'
java -jar .\target\CartService-0.0.1-SNAPSHOT.jar
```

Check http://127.0.0.1:19003/cart and expect 404. After stopping the server,
run `Remove-Item Env:SERVER_PORT` to restore the default for this shell.

Keep SERVER_ADDRESS on loopback until gateway protection is implemented.

## Optional MongoDB tests

Set CART_TEST_MONGODB_URI to an authenticated URI for a separate disposable
test database. Use a different database from cart_service. Tests use random
owner IDs, verify cart operations, owner separation and stale-write rejection,
then remove their own fixtures.

```powershell
.\mvnw.cmd "-Dtest=CartRepositoryIT,CartServiceIT" test
```
