package com.jason.agentgym.data.content.importer

import com.jason.agentgym.data.content.validator.ContentValidationError

/**
 * Result of importing one content package. Failure kinds are explicitly
 * distinguishable so callers can present the right message / recovery path.
 */
sealed interface ContentImportResult {

    /** New content written to the database. */
    data class Imported(
        val packageId: String,
        val contentVersion: String,
    ) : ContentImportResult

    /** The exact same package (packageId + contentVersion + payloadSha256) is already stored. */
    data class AlreadyCurrent(
        val packageId: String,
        val contentVersion: String,
    ) : ContentImportResult

    /** Strict JSON deserialization failed (schema violations: unknown/missing keys). */
    data class MalformedPackage(
        val cause: Throwable,
    ) : ContentImportResult

    /** schemaVersion is not "1.0". */
    data class UnsupportedSchema(
        val schemaVersion: String,
    ) : ContentImportResult

    /** Business validation failed; nothing was written. */
    data class InvalidPackage(
        val errors: List<ContentValidationError>,
    ) : ContentImportResult

    /** Canonical payload SHA-256 does not match the declared integrity value. */
    data class IntegrityMismatch(
        val expected: String,
        val actual: String,
    ) : ContentImportResult

    /** The bundled asset file could not be read. */
    data class BundledAssetMissing(
        val assetPath: String,
    ) : ContentImportResult

    /** A database write failed inside the import transaction. */
    data class StorageFailure(
        val cause: Throwable,
    ) : ContentImportResult
}
