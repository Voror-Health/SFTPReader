package org.endeavourhealth.sftpreader.implementations.medicus;

import org.apache.commons.csv.CSVFormat;

import java.time.format.DateTimeFormatter;
import java.util.regex.Pattern;

/**
 * Medicus IM1 bulk data extracts (https://build.medicus.health/bulk-data-extracts/overview, read 2026-12-07).
 *
 * Each practice sends one ZIP per run:
 * <code>{full|delta}-{odsCode}-{extract definition name}-{yyyy-mm-dd}.zip</code>, with <code>.gpg</code>
 * appended when GPG encrypted and <code>.b64</code> when sent unencrypted over MESH (base64). The ZIP holds
 * one CSV per query, <code>{odsCode}-{table}.csv</code>.
 */
public class MedicusConstants {

    /** the one file type of a raw (downloaded) file; add it to interface_file_type for the interface */
    public static final String FILE_TYPE_EXTRACT = "Extract";

    /** batch identifier and folder name: the run date in the ZIP name */
    public static final DateTimeFormatter BATCH_IDENTIFIER_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    /** full-|delta-, ODS code, definition name (may contain hyphens), date, .zip, optional .gpg / .b64 */
    public static final Pattern RAW_FILE_PATTERN = Pattern.compile(
            "^(full|delta)-([A-Za-z0-9]+)-(.+)-(\\d{4}-\\d{2}-\\d{2})\\.zip(\\.gpg|\\.b64)?$",
            Pattern.CASE_INSENSITIVE);

    /** a CSV inside the ZIP: ODS code (no hyphens), then the table name (with hyphens) */
    public static final Pattern CSV_FILE_PATTERN = Pattern.compile(
            "^([A-Za-z0-9]+)-([A-Za-z0-9]+(?:-[A-Za-z0-9]+)*)\\.csv$",
            Pattern.CASE_INSENSITIVE);

    public static final String SPLIT_FOLDER = "Split";
    public static final String UNZIPPED_FOLDER = "Unzipped";

    /** same format as the MEDICUSCSV transform: comma, " encloses, \ escapes, header row */
    public static final CSVFormat CSV_FORMAT = CSVFormat.DEFAULT.withHeader().withQuote('"').withEscape('\\');

    public static final String TABLE_PATIENT = "patient";
    public static final String TABLE_CODED_ENTRY = "coded-entry";
}
