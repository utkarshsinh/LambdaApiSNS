# LambdaApiSNS

A Java 21 example of processing a JSON file from Amazon S3 and publishing one SNS message per checkout. The [AWS SAM template](template.yaml) connects two Lambda functions.

1. An S3 object creation event triggers [PatientCheckoutLambda](patientcheckout/src/main/java/PatientCheckoutLambda.java). It decodes each object key, reads the JSON array from S3 and publishes each entry to the topic configured by `PATIENT_CHECKOUT_TOPIC`.
2. [BillManagementLambda](patientcheckout/src/main/java/BillManagementLambda.java) receives the SNS notifications, deserializes the messages and prints the records. Use synthetic data only.

## Run the local demo

Use JDK 21 and Maven 3.9. From the repository root, run the [JUnit tests](patientcheckout/src/test/java/PatientCheckoutLambdaTest.java).

```sh
mvn -f patientcheckout/pom.xml test
```

The first run downloads dependencies. The tests call the checkout handler with in-memory S3 and SNS substitutes. They require no AWS credentials, SAM CLI, Docker or deployed resources.

```text
Tests run: 2, Failures: 0, Errors: 0, Skipped: 0
```

## Why decode the key once?

S3 [URL-encodes object keys in event notifications](https://docs.aws.amazon.com/AmazonS3/latest/userguide/notification-content-structure.html). The lookup needs the original filename. A `+` represents a space, `%2B` represents a literal plus sign and `%2520` represents the literal text `%20`. Decoding twice would change the filename again.

| Key in the notification | Key passed to S3 | Mock SNS publishes |
| --- | --- | ---: |
| `inbox%2Fbatch+%2B+%2520.json` | `inbox/batch + %20.json` | 2 |
| `plain.json` | `plain.json` | 0 |
| `caf%C3%A9.json` | `café.json` | 0 |

The first test supplies this synthetic object and checks the contents of both outgoing messages.

```json
[{"firstName":"fixture-A"},{"firstName":"fixture-B"}]
```

The second test sends both remaining keys in a single notification. Each object contains an empty array, so both lookups succeed without publishing anything.

The test fixtures are built in Java. The original SAM scaffold's `events/event.json` is an API Gateway example and does not match this S3 trigger.
