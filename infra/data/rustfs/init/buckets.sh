#!/bin/sh
# Creates the buckets. It runs every time the stack starts, and repeating it changes nothing.
set -eu

s3() {
  curl -sS --fail-with-body --retry 30 --retry-delay 1 --retry-all-errors \
    --aws-sigv4 "aws:amz:us-east-1:s3" --user "$RUSTFS_ACCESS_KEY:$RUSTFS_SECRET_KEY" "$@"
}

# Product images: anyone can read one, nobody can list them (ADR 0003)
s3 -X PUT "$RUSTFS_S3_URL/catalog"
s3 -X PUT "$RUSTFS_S3_URL/catalog?policy" --data-binary @/init/catalog-policy.json

# Documents of the sellers: without a policy, only who has the credentials can read them (ADR 0020)
s3 -X PUT "$RUSTFS_S3_URL/seller-documents"
echo "Buckets ready"
