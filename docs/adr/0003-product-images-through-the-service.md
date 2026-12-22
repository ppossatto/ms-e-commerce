# 0003. Product images are uploaded through catalog-service

- **Status:** Accepted
- **Date:** 2026-12-22
- **Issue:** #2

## Context

Images live in RustFS. They can be uploaded through the service or straight from the browser with presigned URLs.

## Decision

- The browser sends the file to `catalog-service`, which validates it and stores it in RustFS.
- Postgres stores the object key (`products/{productId}/{uuid}.{ext}`), never the URL. The URL is built in the response.
- V1 accepts images only: JPEG, PNG or WebP, up to 5 MB each. The type is checked from the file content, not from its name.
- Up to 5 images per product. Position 0 is the main image. A product needs at least one image to be `ACTIVE`, so deleting the last image of an `ACTIVE` product returns 422.
- Product images are public to read. Seller documents are private and read through short-lived presigned URLs (#20).

## Consequences

- Permissions and validation stay in one place.
- Changing the domain or adding a CDN needs no data migration.
- Uploads use bandwidth and memory of the service, so files must be streamed. SafeLine and Traefik must allow the upload size.
- RustFS and Postgres share no transaction: if the insert fails, the uploaded object is deleted.
