import com.amazonaws.services.lambda.runtime.events.S3Event;
import com.amazonaws.services.s3.AmazonS3;
import com.amazonaws.services.s3.AmazonS3ClientBuilder;
import com.amazonaws.services.s3.model.S3Object;
import com.amazonaws.services.sns.AmazonSNS;
import com.amazonaws.services.sns.AmazonSNSClientBuilder;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

public class PatientCheckoutLambda {
    private final AmazonS3 s3;
    private final AmazonSNS sns;
    private final String topicArn;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public PatientCheckoutLambda() {
        this(AmazonS3ClientBuilder.defaultClient(), AmazonSNSClientBuilder.defaultClient(),
                System.getenv("PATIENT_CHECKOUT_TOPIC"));
    }

    PatientCheckoutLambda(AmazonS3 s3, AmazonSNS sns, String topicArn) {
        this.s3 = s3;
        this.sns = sns;
        this.topicArn = topicArn;
    }

    public void handler(S3Event event) {
        event.getRecords().forEach(record -> {
            String bucket = record.getS3().getBucket().getName();
            String key = record.getS3().getObject().getUrlDecodedKey();
            PatientCheckoutEvent[] checkouts;
            try (S3Object object = s3.getObject(bucket, key)) {
                checkouts = objectMapper.readValue(object.getObjectContent(), PatientCheckoutEvent[].class);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
            publishMessageToSNS(Arrays.asList(checkouts));
        });
    }

    private void publishMessageToSNS(List<PatientCheckoutEvent> patientCheckoutEvents) {
        patientCheckoutEvents.forEach(checkoutEvent -> {
            try {
                sns.publish(topicArn, objectMapper.writeValueAsString(checkoutEvent));
            } catch (JsonProcessingException e) {
                throw new RuntimeException(e);
            }
        });
    }
}
