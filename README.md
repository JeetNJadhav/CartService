# CartService

Spring Boot 4.1.4 project for the Scaler e-commerce cart. This first increment
starts an embedded web server on 127.0.0.1:9003. No cart routes are registered.
It runs without MongoDB, Redis, Kafka, Kong or any other microservice.

## Build and run on Windows

Install JDK 17, set JAVA_HOME to the JDK directory and open PowerShell in
the repository root. The Maven Wrapper downloads Maven 3.9.11 and dependencies
on first use.

```powershell
.\mvnw.cmd --version
.\mvnw.cmd clean package
java -jar .\target\CartService-0.0.1-SNAPSHOT.jar
```

Confirm the wrapper reports Java 17. The build runs the Spring context test.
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

No .env file is required. To test a different port in PowerShell, run the
following after stopping the first instance.

```powershell
$env:SERVER_PORT = '19003'
java -jar .\target\CartService-0.0.1-SNAPSHOT.jar
```

Check http://127.0.0.1:19003/cart and expect 404. After stopping the server,
run `Remove-Item Env:SERVER_PORT` to restore the default for this shell.

Alternatively, copy .env.example to .env in the project root and edit the
KEY=value entries. Process environment variables take precedence. Keep
SERVER_ADDRESS on loopback until gateway protection is implemented.
Never commit local .env files or credentials.
