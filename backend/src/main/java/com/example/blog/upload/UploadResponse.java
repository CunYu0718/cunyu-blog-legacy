package com.example.blog.upload;

public record UploadResponse(
        String url,
        String filename,
        long size,
        Integer width,
        Integer height
) {
}
