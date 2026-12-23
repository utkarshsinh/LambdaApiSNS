import com.amazonaws.services.lambda.runtime.events.S3Event;
import com.amazonaws.services.lambda.runtime.events.models.s3.S3EventNotification.S3BucketEntity;
import com.amazonaws.services.lambda.runtime.events.models.s3.S3EventNotification.S3Entity;
import com.amazonaws.services.lambda.runtime.events.models.s3.S3EventNotification.S3EventNotificationRecord;
import com.amazonaws.services.lambda.runtime.events.models.s3.S3EventNotification.S3ObjectEntity;
import com.amazonaws.services.s3.AbstractAmazonS3;
import com.amazonaws.services.s3.model.S3Object;
import com.amazonaws.services.sns.AbstractAmazonSNS;
import com.amazonaws.services.sns.model.PublishResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

public class PatientCheckoutLambdaTest {
    private static final String BUCKET = "synthetic-checkouts";
    private static final String TOPIC = "test-topic";
    private final List<String> reads = new ArrayList<>();
    private final List<String> messages = new ArrayList<>();

    @Test
    public void decodesTheObjectKeyOnceAndPublishesEachCheckout() throws IOException {
        String key = "inbox/batch + %20.json";
        var handler = handlerWithObjects(Map.of(key, """
                [{"firstName":"fixture-A"},{"firstName":"fixture-B"}]
                """));

        handler.handler(new S3Event(List.of(record("inbox%2Fbatch+%2B+%2520.json"))));

        assertEquals(List.of(key), reads);
        assertEquals(2, messages.size());
        var mapper = new ObjectMapper();
        assertEquals("fixture-A", mapper.readTree(messages.get(0)).get("firstName").asText());
        assertEquals("fixture-B", mapper.readTree(messages.get(1)).get("firstName").asText());
    }

    @Test
    public void handlesPlainAndUtf8KeysInTheSameNotification() {
        var handler = handlerWithObjects(Map.of("plain.json", "[]", "caf\u00e9.json", "[]"));

        handler.handler(new S3Event(List.of(record("plain.json"), record("caf%C3%A9.json"))));

        assertEquals(List.of("plain.json", "caf\u00e9.json"), reads);
        assertEquals(0, messages.size());
    }

    private PatientCheckoutLambda handlerWithObjects(Map<String, String> objects) {
        var s3 = new AbstractAmazonS3() {
            @Override
            public S3Object getObject(String bucket, String key) {
                assertEquals(BUCKET, bucket);
                reads.add(key);
                String json = objects.get(key);
                assertNotNull("Unexpected S3 key: " + key, json);
                var object = new S3Object();
                object.setObjectContent(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
                return object;
            }
        };
        var sns = new AbstractAmazonSNS() {
            @Override
            public PublishResult publish(String topicArn, String message) {
                assertEquals(TOPIC, topicArn);
                messages.add(message);
                return new PublishResult();
            }
        };
        return new PatientCheckoutLambda(s3, sns, TOPIC);
    }

    private static S3EventNotificationRecord record(String encodedKey) {
        var bucket = new S3BucketEntity(BUCKET, null, null);
        var object = new S3ObjectEntity(encodedKey, 0L, null, null, null);
        var s3 = new S3Entity("test", bucket, object, "1.0");
        return new S3EventNotificationRecord("us-east-1", "ObjectCreated:Put", "aws:s3",
                "2026-01-01T00:00:00Z", "2.1", null, null, s3, null);
    }
}
