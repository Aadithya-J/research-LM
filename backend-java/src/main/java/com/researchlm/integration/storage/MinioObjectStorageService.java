package com.researchlm.integration.storage;

import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.SetBucketPolicyArgs;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.util.UUID;

/** Stores generated media in MinIO or another S3-compatible endpoint. */
@Service
public class MinioObjectStorageService {

    private static final Logger log = LoggerFactory.getLogger(MinioObjectStorageService.class);

    private final MinioClient client;
    private final String publicUrl;
    private final String bucket;
    private volatile boolean bucketReady;

    public MinioObjectStorageService(
            @Value("${app.storage.minio.endpoint:http://localhost:9000}") String endpoint,
            @Value("${app.storage.minio.public-url:http://localhost:9000}") String publicUrl,
            @Value("${app.storage.minio.access-key:minioadmin}") String accessKey,
            @Value("${app.storage.minio.secret-key:minioadmin}") String secretKey,
            @Value("${app.storage.minio.bucket:researchlm-files}") String bucket) {
        this.client = MinioClient.builder()
                .endpoint(endpoint)
                .credentials(accessKey, secretKey)
                .build();
        this.publicUrl = trimTrailingSlash(publicUrl);
        this.bucket = bucket == null || bucket.isBlank() ? "researchlm-files" : bucket.trim();
    }

    public String uploadAudio(byte[] audio, UUID notebookId, String extension, String contentType) {
        if (audio == null || audio.length == 0) throw new IllegalArgumentException("Audio content is empty");
        ensureBucket();
        String safeExtension = extension == null || extension.isBlank() ? "wav" : extension.replaceAll("[^a-zA-Z0-9]", "");
        String key = "audios/" + notebookId + "_audio_overview_" + UUID.randomUUID() + "." + safeExtension;
        try {
            client.putObject(PutObjectArgs.builder()
                    .bucket(bucket)
                    .object(key)
                    .stream(new ByteArrayInputStream(audio), audio.length, -1)
                    .contentType(contentType == null ? "application/octet-stream" : contentType)
                    .build());
            return publicUrl + "/" + bucket + "/" + key;
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to upload audio to object storage", ex);
        }
    }

    private synchronized void ensureBucket() {
        if (bucketReady) return;
        try {
            if (!client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
                client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            }
            // Local MinIO is intentionally public for the browser audio player.
            // Production deployments should replace this with a CDN or signed URL.
            String policy = "{\"Version\":\"2012-10-17\",\"Statement\":[{"
                    + "\"Effect\":\"Allow\",\"Principal\":{\"AWS\":[\"*\"]},"
                    + "\"Action\":[\"s3:GetObject\"],\"Resource\":[\"arn:aws:s3:::"
                    + bucket + "/*\"]}]}";
            client.setBucketPolicy(SetBucketPolicyArgs.builder().bucket(bucket).config(policy).build());
            bucketReady = true;
        } catch (Exception ex) {
            log.warn("Unable to initialize MinIO bucket {}: {}", bucket, ex.getMessage());
            throw new IllegalStateException("Object storage is not available", ex);
        }
    }

    private String trimTrailingSlash(String value) {
        return value == null ? "" : value.replaceAll("/+$", "");
    }
}
