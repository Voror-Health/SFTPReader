package org.endeavourhealth.sftpreader.implementations.medicus;

import org.apache.commons.io.FilenameUtils;
import org.endeavourhealth.sftpreader.implementations.SftpFilenameParser;
import org.endeavourhealth.sftpreader.model.db.DbConfiguration;
import org.endeavourhealth.sftpreader.model.exceptions.SftpFilenameParseException;
import org.endeavourhealth.sftpreader.utilities.RemoteFile;

import java.io.File;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Date;
import java.util.regex.Matcher;

/**
 * Raw files are the practice ZIPs (file type "Extract", batch = run date). After splitting, files are
 * <code>{batch date}/Split/{ODS}/{ODS}-{table}.csv</code>: the file type is the table name and the date
 * comes from the folder.
 */
public class MedicusFilenameParser extends SftpFilenameParser {

    private String fileTypeIdentifier;
    private LocalDate extractDate;
    private String odsCode;
    private boolean full;
    private String encoding; //"", ".gpg" or ".b64"

    public MedicusFilenameParser(boolean isRawFile, RemoteFile remoteFile, DbConfiguration dbConfiguration) {
        super(isRawFile, remoteFile, dbConfiguration);
    }

    @Override
    protected void parseFilename(boolean isRawFile) throws SftpFilenameParseException {
        String fileName = remoteFile.getFilename();
        if (isRawFile) {
            RawFile raw = parseRawFileName(fileName);
            if (raw == null) {
                throw new SftpFilenameParseException("File " + fileName + " is not a Medicus extract ZIP ({full|delta}-{odsCode}-{name}-{yyyy-mm-dd}.zip[.gpg|.b64])");
            }
            this.fileTypeIdentifier = MedicusConstants.FILE_TYPE_EXTRACT;
            this.extractDate = raw.date;
            this.odsCode = raw.odsCode;
            this.full = raw.full;
            this.encoding = raw.encoding;

        } else {
            String[] csv = parseCsvFileName(fileName);
            if (csv == null) {
                throw new SftpFilenameParseException("File " + fileName + " is not a Medicus {odsCode}-{table}.csv file");
            }
            this.odsCode = csv[0];
            this.fileTypeIdentifier = csv[1];
            this.extractDate = findDateInParentFolders(remoteFile.getFullPath());
            if (this.extractDate == null) {
                throw new SftpFilenameParseException("No yyyy-MM-dd batch folder above " + remoteFile.getFullPath());
            }
        }
    }

    @Override
    public String generateBatchIdentifier() {
        return extractDate.format(MedicusConstants.BATCH_IDENTIFIER_FORMAT);
    }

    @Override
    public String generateFileTypeIdentifier() {
        return fileTypeIdentifier;
    }

    @Override
    public boolean isFileNeeded() {
        return true;
    }

    @Override
    public boolean ignoreUnknownFileTypes() {
        return false;
    }

    @Override
    public Date getExtractDate() {
        return Date.from(extractDate.atStartOfDay(ZoneId.systemDefault()).toInstant());
    }

    public String getOdsCode() {
        return odsCode;
    }

    public boolean isFull() {
        return full;
    }

    public static LocalDate parseBatchIdentifier(String batchIdentifier) {
        return LocalDate.parse(batchIdentifier, MedicusConstants.BATCH_IDENTIFIER_FORMAT);
    }

    // ---------------------------------------------------------------- static parsing, used by the other classes and tests

    public static class RawFile {
        public final boolean full;
        public final String odsCode;
        public final String definitionName;
        public final LocalDate date;
        /** "", ".gpg" or ".b64", lower case */
        public final String encoding;

        RawFile(boolean full, String odsCode, String definitionName, LocalDate date, String encoding) {
            this.full = full;
            this.odsCode = odsCode;
            this.definitionName = definitionName;
            this.date = date;
            this.encoding = encoding;
        }
    }

    /**
     * null if the name isn't a Medicus extract ZIP
     */
    public static RawFile parseRawFileName(String fileName) {
        if (fileName == null) {
            return null;
        }
        Matcher m = MedicusConstants.RAW_FILE_PATTERN.matcher(FilenameUtils.getName(fileName));
        if (!m.matches()) {
            return null;
        }
        LocalDate date;
        try {
            date = LocalDate.parse(m.group(4), MedicusConstants.BATCH_IDENTIFIER_FORMAT);
        } catch (DateTimeParseException ex) {
            return null;
        }
        String encoding = m.group(5) == null ? "" : m.group(5).toLowerCase();
        return new RawFile(m.group(1).equalsIgnoreCase("full"), m.group(2).toUpperCase(), m.group(3), date, encoding);
    }

    /**
     * {odsCode, table} (ODS upper case, table lower case), or null
     */
    public static String[] parseCsvFileName(String fileName) {
        if (fileName == null) {
            return null;
        }
        Matcher m = MedicusConstants.CSV_FILE_PATTERN.matcher(FilenameUtils.getName(fileName));
        if (!m.matches()) {
            return null;
        }
        return new String[]{m.group(1).toUpperCase(), m.group(2).toLowerCase()};
    }

    /**
     * walks up the path to the first folder named yyyy-MM-dd (the batch folder)
     */
    public static LocalDate findDateInParentFolders(String path) {
        File f = new File(path).getParentFile();
        while (f != null) {
            try {
                return LocalDate.parse(f.getName(), MedicusConstants.BATCH_IDENTIFIER_FORMAT);
            } catch (DateTimeParseException ex) {
                f = f.getParentFile();
            }
        }
        return null;
    }
}
