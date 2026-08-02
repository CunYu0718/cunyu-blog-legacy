package com.example.blog.post;

public record PostArchivePeriod(
        int year,
        int month,
        long postCount
) {
}
