package com.parikshahub.common.storage;

import io.minio.GetObjectArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.InputStream;

/**
 * Thin wrapper around the MinIO (S3-compatible) client, shared by every
 * service that needs to store a file - admit card PDFs, scanned OMR images,
 * candidate photos. Configuration comes from application.yml (minio.*),
 * which in turn reads MINIO_* environment variables set in docker-compose.yml.
 */
@Component
public class ObjectStorageClient {

    private final MinioClient minioClient;
    private final String bucket;

    public ObjectStorageClient(
            @Value("${minio.endpoint:http://localhost:9000}") String endpoint,
            @Value("${minio.access-key:pariksha}") String accessKey,
            @Value("${minio.secret-key:pariksha_secret}") String secretKey,
            @Value("${minio.bucket:parikshahub}") String bucket) {
        this.minioClient = MinioClient.builder()
                .endpoint(endpoint)
                .credentials(accessKey, secretKey)
                .build();
        this.bucket = bucket;
    }

    public void putObject(String objectKey, byte[] content, String contentType) {
        try {
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectKey)
                    .stream(new ByteArrayInputStream(content), content.length, -1)
                    .contentType(contentType)
                    .build());
        } catch (Exception ex) {
            // The MinIO client declares several different checked exception
            // types for "something went wrong talking to storage" - we wrap
            // them all the same way so callers only need to handle one type.
            throw new IllegalStateException("Failed to upload object " + objectKey + " to bucket " + bucket, ex);
        }
    }

    public byte[] getObject(String objectKey) {
        try (InputStream stream = minioClient.getObject(GetObjectArgs.builder()
                .bucket(bucket)
                .object(objectKey)
                .build())) {
            return stream.readAllBytes();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to download object " + objectKey + " from bucket " + bucket, ex);
        }
    }
}
