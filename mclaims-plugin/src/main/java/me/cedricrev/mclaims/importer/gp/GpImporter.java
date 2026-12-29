package me.cedricrev.mclaims.importer.gp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import me.cedricrev.mclaims.importer.ClaimImporter;
import me.cedricrev.mclaims.model.Claim;
import me.cedricrev.mclaims.service.ClaimService;

public final class GpImporter implements ClaimImporter {

    private final ClaimService claims;
    private final GpFlatfileParser parser;
    private final Runnable postImportHook;
    private final Predicate<String> worldExists;

    public GpImporter(ClaimService claims, Runnable postImportHook) {
        this(claims, postImportHook, world -> true);
    }

    public GpImporter(ClaimService claims, Runnable postImportHook, Predicate<String> worldExists) {
        this.claims = claims;
        this.parser = new GpFlatfileParser();
        this.postImportHook = postImportHook;
        this.worldExists = worldExists == null ? world -> true : worldExists;
    }

    @Override
    public String id() {
        return "griefprevention";
    }

    @Override
    public ImportReport run(ImportOptions options) {
        Path source = options.sourceDirectory();
        if (source == null || !Files.isDirectory(source)) {
            return ImportReport.aborted(id(), options.dryRun(),
                    "GriefPreventionData directory not found at " + source);
        }

        if (!options.dryRun() && !options.force() && !this.claims.allClaims().isEmpty()) {
            return ImportReport.aborted(id(), false,
                    "MClaims already has " + this.claims.allClaims().size()
                            + " claims. Re-run with --force to replace existing claims, or --dry-run to preview.");
        }

        GpFlatfileParser.ParsedData parsed = this.parser.parse(source);
        List<String> warnings = new ArrayList<>(parsed.warnings());
        List<Claim> inLoadedWorlds = new ArrayList<>(parsed.claims().size());
        for (Claim claim : parsed.claims()) {
            if (!this.worldExists.test(claim.bounds().world())) {
                warnings.add("Skipping claim #" + claim.id() + ": world '" + claim.bounds().world() + "' is not loaded.");
                continue;
            }
            inLoadedWorlds.add(claim);
        }
        List<Claim> validated = validateHierarchy(inLoadedWorlds, warnings);

        if (options.dryRun()) {
            return new ImportReport(
                    id(),
                    true,
                    false,
                    "",
                    parsed.claims().size(),
                    parsed.subdivisions(),
                    parsed.adminClaims(),
                    parsed.players().size(),
                    0,
                    0,
                    parsed.nextClaimId(),
                    warnings
            );
        }

        this.claims.importAll(validated, parsed.players(), parsed.nextClaimId(), options.force()).join();
        if (this.postImportHook != null) {
            this.postImportHook.run();
        }

        return new ImportReport(
                id(),
                false,
                false,
                "",
                parsed.claims().size(),
                parsed.subdivisions(),
                parsed.adminClaims(),
                parsed.players().size(),
                validated.size(),
                parsed.players().size(),
                this.claims.peekNextClaimId(),
                warnings
        );
    }

    private static List<Claim> validateHierarchy(List<Claim> parsed, List<String> warnings) {
        Map<Long, Claim> byId = new HashMap<>();
        for (Claim claim : parsed) {
            byId.put(claim.id(), claim);
        }
        List<Claim> valid = new ArrayList<>(parsed.size());
        for (Claim claim : parsed) {
            if (claim.parentId() != null && !byId.containsKey(claim.parentId())) {
                warnings.add("Skipping orphan subdivision #" + claim.id()
                        + " (missing parent #" + claim.parentId() + ").");
                continue;
            }
            if (claim.parentId() != null && claim.ownerId() == null) {
                claim.setOwnerId(rootOwner(claim, byId));
            }
            valid.add(claim);
        }
        return valid;
    }

    private static UUID rootOwner(Claim claim, Map<Long, Claim> byId) {
        Claim current = claim;
        Set<Long> seen = new HashSet<>();
        while (current.parentId() != null && seen.add(current.id())) {
            Claim parent = byId.get(current.parentId());
            if (parent == null) {
                break;
            }
            current = parent;
        }
        return current.ownerId();
    }
}
