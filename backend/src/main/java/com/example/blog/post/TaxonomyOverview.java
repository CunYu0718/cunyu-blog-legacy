package com.example.blog.post;

import java.util.List;

public record TaxonomyOverview(
        List<TaxonomyItem> categories,
        List<TaxonomyItem> tags
) {
}
