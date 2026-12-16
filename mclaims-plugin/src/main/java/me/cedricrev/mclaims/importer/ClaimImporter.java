package me.cedricrev.mclaims.importer;

import java.nio.file.Path;
import java.util.List;

public interface ClaimImporter {

    record ImportOptions(Path sourceDirectory, boolean dryRun, boolean force) {
    }

    record ImportReport(
            String sourceName,
            boolean dryRun,
            boolean aborted,
            String abortReason,
            int claimsParsed,
            int subdivisionsParsed,
            int adminClaimsParsed,
            int playersParsed,
            int claimsImported,
            int playersImported,
            long nextClaimId,
            List<String> warnings
    ) {

        public ImportReport {
            warnings = warnings == null ? List.of() : List.copyOf(warnings);
        }

        public static ImportReport aborted(String sourceName, boolean dryRun, String reason) {
            return new ImportReport(sourceName, dryRun, true, reason, 0, 0, 0, 0, 0, 0, 0L, List.of());
        }
    }

    String id();

    ImportReport run(ImportOptions options);
}
