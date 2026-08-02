UPDATE posts
SET cover_image_url = '/images/hero-anime-blue.jpg'
WHERE cover_image_url IS NULL OR TRIM(cover_image_url) = '';

UPDATE post_revisions
SET cover_image_url = '/images/hero-anime-blue.jpg'
WHERE cover_image_url IS NULL OR TRIM(cover_image_url) = '';

ALTER TABLE posts MODIFY cover_image_url VARCHAR(500) NOT NULL;
ALTER TABLE post_revisions MODIFY cover_image_url VARCHAR(500) NOT NULL;
