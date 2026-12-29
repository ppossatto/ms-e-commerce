# 0003. Product images are uploaded through catalog-service

- **Status:** Accepted
- **Date:** 2026-12-22
- **Issue:** #2

## Context

Images live in RustFS. They can be uploaded through the service or straight from the browser with presigned URLs.

## Decision

- The browser sends the file to `catalog-service`, which validates it and stores it in RustFS.
- Postgres stores the object key (`products/{productId}/{uuid}.{ext}`), never the URL. The URL is built in the response.
- V1 accepts images only: JPEG, PNG or WebP, up to 5 MB each. The type is checked from the first bytes of the content, not from its name.
- Up to 5 images per product. Position 0 is the main image. A product needs at least one image to be `ACTIVE`, so deleting the last image of an `ACTIVE` product returns 422. After deleting any other image, the next ones move one position.
- The file is stored before the transaction, so that a slow upload does not hold a database connection. The transaction locks the product and counts its images again.
- A file is deleted after the commit. If RustFS fails then, the image is gone from the store and its file stays there: it is reported (`dependency_errors_total`), and nothing deletes it later.
- The bucket `catalog` allows everyone to read `products/*` and nothing else, not even to list it. The deploy creates it (`infra/data/rustfs/init`), so the service needs no permission to create buckets, and it starts without RustFS.
- Product images are public to read. Seller documents are private and read through short-lived presigned URLs (#20).

## Consequences

- Permissions and validation stay in one place.
- A key is never used again, so the browser keeps an image for a year without asking for it.
- Changing the domain or adding a CDN needs no data migration.
- Uploads use bandwidth and memory of the service, so files must be streamed. SafeLine and Traefik must allow the upload size.
- RustFS and Postgres share no transaction: if the insert fails, the uploaded object is deleted.
