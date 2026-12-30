package com.ppossatto.customer.domain.port.out;

import com.ppossatto.customer.domain.model.ApplicationDocument;
import com.ppossatto.customer.domain.model.DocumentLink;
import com.ppossatto.customer.domain.model.FileType;
import com.ppossatto.customer.domain.model.UploadedFile;

/** Where the files of the documents are. They are private. */
public interface DocumentStorage {

    /** Throws DependencyException when the storage does not work. */
    void store(String key, FileType type, UploadedFile file);

    /** It never fails: a file that could not be deleted is reported and left there. */
    void delete(String key);

    /** A link to download the document with its original name. It expires soon. */
    DocumentLink link(ApplicationDocument document);
}
