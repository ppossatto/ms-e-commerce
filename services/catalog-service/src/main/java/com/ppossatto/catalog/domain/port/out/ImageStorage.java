package com.ppossatto.catalog.domain.port.out;

import com.ppossatto.catalog.domain.model.ImageFile;
import com.ppossatto.catalog.domain.model.ImageType;

/** Where the files of the images are. Anyone can read them. */
public interface ImageStorage {

    /** Throws DependencyException when the storage does not work. */
    void store(String key, ImageType type, ImageFile file);

    /** It never fails: a file that could not be deleted is only space, so it is reported and left there. */
    void delete(String key);
}
