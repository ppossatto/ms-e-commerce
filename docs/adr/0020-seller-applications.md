# 0020. Applications to become a seller

- **Status:** Accepted
- **Date:** 2026-12-30
- **Issue:** #20

## Context

A customer sends the data and three documents of a company, and an admin accepts it as a seller or not. One of the documents is the DNI or NIE of a person.

## Decision

- **One application per customer,** keyed by the Keycloak `sub`: `DRAFT` → `SUBMITTED` → `APPROVED` or `REJECTED`. A rejected one is corrected and sent again.
- **The documents are uploaded first,** one by one, and they stay in the draft. Sending the application needs the three. While it is `SUBMITTED` or `APPROVED`, the customer cannot change anything (409).
- **Files:** PDF, JPEG or PNG, up to 10 MB, one of each type. The type is checked from the first bytes. A new file replaces the old one.
- **Private bucket** `seller-documents`, without a policy. Only an admin opens a document, with a presigned URL that expires in 5 minutes and always downloads the file.
- **The admin never sees a draft:** the customer did not send it.
- **The documents do not stay forever:** 30 days after the last change of a draft, and 90 after a rejection. The ones of an approved seller stay in V1. The times are configurable.
- **NIF of companies only,** with its control character. Two approved sellers cannot have the same one.
- **Approving** gives the role `seller` in Keycloak first, and then saves the status and the event. If Keycloak is down, nothing changes, and repeating it is safe.
- **Events:** `customer.seller-approved.v1` has the `sub` and the name of the store, which is public. `customer.seller-rejected.v1` has only the `sub`: the reason is free text and can have personal data (ADR 0009).
- The name and the email of the applicant are copied from the token when the application is sent, to answer it later (#26).

## Consequences

- RustFS and Postgres share no transaction. If a file cannot be deleted, it is reported (`dependency_errors_total`) and stays there.
- A presigned URL works only for the host that was signed: `RUSTFS_PUBLIC_URL` is the address of RustFS in the browser, and a proxy in front of it must keep the `Host` header.
- The files come from strangers and nothing looks for viruses in them. To decide before PROD (#37).
- A lawyer must check the times before PROD.
