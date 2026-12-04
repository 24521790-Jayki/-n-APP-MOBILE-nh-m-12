package com.example.group12.metadata;

import com.example.group12.parser.EpubMetadata;

import java.util.List;

/**
 * Interface for external book metadata discovery adapters.
 */
public interface BookMetadataProvider {

    String getProviderName();

    List<BookMetadataCandidate> search(EpubMetadata queryMetadata);
}
