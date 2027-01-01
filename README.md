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
during saves. Version 0 in responses means no document exists. Stored versions
start at 0 and appear as 1 or higher in responses to distinguish the first save.

## Pricing and concurrent changes

Set PRODUCT_CATALOG_BASE_URL to the private ProductCatalogService origin
(default http://localhost:9001). The service needs the anonymous batch lookup
from [ProductCatalogService #7](https://github.com/JeetNJadhav/ProductCatalogService/pull/7).
Use private DNS in containers or AWS. CATALOG_CONNECT_TIMEOUT and
CATALOG_READ_TIMEOUT default to 2s and 3s. Use positive durations.

- A nonempty cart uses one POST /products/by-ids per pricing attempt. Prices
  come from the catalog. MongoDB stores no prices. Unavailable lines count
  towards totalItems but contribute nothing to totalAmount. Checkout belongs
  to OrderService and must recheck availability and prices.
- Add and update validate the target before saving. A failed lookup blocks
  these changes. Removal can succeed without pricing. Clear needs no catalog.
- Generate a UUID per add and reuse it on retries. The cart stores the latest
  100 successful add keys and ignores keys older than 24 hours. After either
  limit a retry can add again. A replay returns the current cart. Changing the
  payload for a remembered key conflicts. Clearing keeps the keys.
- Adds retry competing writes up to three attempts including the first.
  Update, remove and clear use the last reviewed version. Refresh on conflict
  before deciding whether to repeat a change. Removing an absent item is a no-op.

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

Expect HTTP 404 because the cart controller is deliberately unregistered. A connection error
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

## Optional integration tests

Set CART_TEST_MONGODB_URI in PowerShell to an authenticated URI for a
disposable database separate from cart_service. The repository test needs
only MongoDB. For CartServiceIT also start the catalog with MySQL and pick
two distinct, active product UUIDs. These tests read the products and delete
only their own randomly generated carts.

```powershell
.\mvnw.cmd "-Dtest=CartRepositoryIT" test
$env:PRODUCT_CATALOG_BASE_URL = 'http://localhost:9001'
$env:CART_TEST_PRODUCT_ID = Read-Host 'First product UUID'
$env:CART_TEST_OTHER_ID = Read-Host 'Second product UUID'
.\mvnw.cmd "-Dtest=CartRepositoryIT,CartServiceIT" test
```

The tests check stale writes, isolation between owners, real batch pricing,
replays after clearing, and concurrent adds with identical and distinct keys.

## HTTP contract for the security PR

The default tests exercise these mappings only in standalone MockMvc.
The running application has no cart endpoints. Keep them disabled until the
gateway filter supplies the verified owner UUID as a server request attribute.

After gateway protection is deployed, copy the folder in Cart.postman_collection.json
under Kong-new. Use its existing login and CSRF scripts with a disposable
account. Set gateway_url to http://localhost:18000 locally, product_id to
an active UUID and request_id to a fresh UUID. The folder captures cart_version
from successful responses. The last request clears the entire test cart.

| Method and path under {{gateway_url}} | JSON body or header | Expected result |
| --- | --- | --- |
| GET /cart | None | 200 with items, totals and version |
| POST /cart/items | Idempotency-Key header and `{"productId":"{{product_id}}","quantity":2}` | 200, replay leaves quantity unchanged |
| PUT /cart/items/{{product_id}} | `{"quantity":5,"version":{{cart_version}}}` | 200 with quantity 5 |
| DELETE /cart/items/{{product_id}} | X-Cart-Version header set to {{cart_version}} | 200 or 204 if remaining prices unavailable |
| DELETE /cart | X-Cart-Version header set to {{cart_version}} | 200 with empty cart |

Send JSON with Content-Type application/json. After 204, review before the next
versioned change. Test invalid quantity (400), missing product on add (404),
changed payload for the same key or stale version (409), and catalog outage
on add (503). Restore the catalog and retry the original key once.
Authentication, CSRF, forged headers and cross-account access still require
gateway verification before release.
