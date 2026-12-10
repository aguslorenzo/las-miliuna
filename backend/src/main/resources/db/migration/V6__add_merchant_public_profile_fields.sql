-- V6: Add optional public profile fields to merchants for the public storefront

ALTER TABLE merchants
    ADD COLUMN public_bio TEXT,
    ADD COLUMN cover_image_url TEXT,
    ADD COLUMN location VARCHAR(120),
    ADD COLUMN instagram_handle VARCHAR(100);
