package org.endeavourhealth.sftpreader.implementations.medicus;

import org.apache.commons.io.FilenameUtils;
import org.endeavourhealth.sftpreader.model.db.Batch;
import org.endeavourhealth.sftpreader.model.db.BatchFile;
import org.endeavourhealth.sftpreader.model.db.DbConfiguration;
import org.endeavourhealth.sftpreader.model.db.DbInstanceEds;
import org.endeavourhealth.sftpreader.model.exceptions.SftpValidationException;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class MedicusHelper {

    public static String getTempBatchDir(DbInstanceEds instanceConfiguration, DbConfiguration dbConfiguration, Batch batch) {
        String dir = FilenameUtils.concat(instanceConfiguration.getTempDirectory(), dbConfiguration.getLocalRootPath());
        return FilenameUtils.concat(dir, batch.getLocalRelativePath());
    }

    public static String getStorageBatchDir(DbInstanceEds instanceConfiguration, DbConfiguration dbConfiguration, Batch batch) {
        String dir = FilenameUtils.concat(instanceConfiguration.getSharedStoragePath(), dbConfiguration.getLocalRootPath());
        return FilenameUtils.concat(dir, batch.getLocalRelativePath());
    }

    /** where a practice's CSVs are unzipped to: {temp batch dir}/Unzipped/{ODS} */
    public static File getUnzippedDir(String tempBatchDir, String odsCode) {
        return new File(new File(tempBatchDir, MedicusConstants.UNZIPPED_FOLDER), odsCode);
    }

    /**
     * the practice ZIPs of a batch by ODS code. Fails if a file isn't a Medicus ZIP or a practice
     * has more than one ZIP in the batch (e.g. a full and a delta for the same day)
     */
    public static Map<String, MedicusFilenameParser.RawFile> findZipsByOdsCode(Batch batch) throws SftpValidationException {
        Map<String, MedicusFilenameParser.RawFile> ret = new TreeMap<>();
        Map<String, String> names = new HashMap<>();
        for (BatchFile batchFile : batch.getBatchFiles()) {
            String name = batchFile.getFilename();
            MedicusFilenameParser.RawFile raw = MedicusFilenameParser.parseRawFileName(name);
            if (raw == null) {
                throw new SftpValidationException("Unexpected file " + name + " in Medicus batch " + batch.getBatchIdentifier());
            }
            if (ret.containsKey(raw.odsCode)) {
                throw new SftpValidationException("Medicus batch " + batch.getBatchIdentifier() + " has two extracts for "
                        + raw.odsCode + ": " + names.get(raw.odsCode) + " and " + name);
            }
            ret.put(raw.odsCode, raw);
            names.put(raw.odsCode, name);
        }
        return ret;
    }

    /**
     * unzips a practice extract into destDir (flat). Every entry must be an {odsCode}-{table}.csv for the
     * practice the ZIP is named for, with no ".." and no duplicates. Returns the file names written.
     */
    public static List<String> unzipExtract(InputStream zipStream, File destDir, String odsCode) throws IOException, SftpValidationException {
        if (!destDir.exists() && !destDir.mkdirs()) {
            throw new IOException("Failed to create " + destDir);
        }

        List<String> ret = new ArrayList<>();
        try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(zipStream))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                String entryName = entry.getName();
                if (entryName.contains("..")) {
                    throw new SftpValidationException("Unsafe entry " + entryName + " in Medicus extract for " + odsCode);
                }
                String name = FilenameUtils.getName(entryName);
                String[] csv = MedicusFilenameParser.parseCsvFileName(name);
                if (csv == null) {
                    throw new SftpValidationException("Unexpected entry " + entryName + " in Medicus extract for " + odsCode);
                }
                if (!csv[0].equalsIgnoreCase(odsCode)) {
                    throw new SftpValidationException("Entry " + entryName + " is for " + csv[0] + " but the extract is for " + odsCode);
                }
                if (ret.contains(name)) {
                    throw new SftpValidationException("Entry " + name + " appears twice in Medicus extract for " + odsCode);
                }
                File out = new File(destDir, name);
                Files.copy(zis, out.toPath(), StandardCopyOption.REPLACE_EXISTING);
                ret.add(name);
            }
        }

        if (ret.isEmpty()) {
            throw new SftpValidationException("Medicus extract for " + odsCode + " has no CSV files");
        }
        return ret;
    }
}
