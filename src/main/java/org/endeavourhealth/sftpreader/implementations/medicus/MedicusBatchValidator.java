package org.endeavourhealth.sftpreader.implementations.medicus;

import org.endeavourhealth.sftpreader.implementations.SftpBatchValidator;
import org.endeavourhealth.sftpreader.model.DataLayerI;
import org.endeavourhealth.sftpreader.model.db.Batch;
import org.endeavourhealth.sftpreader.model.db.DbConfiguration;
import org.endeavourhealth.sftpreader.model.db.DbInstanceEds;
import org.endeavourhealth.sftpreader.model.exceptions.SftpValidationException;

import java.io.File;

/**
 * A batch is the ZIPs of one run date. Each practice must have exactly one ZIP, and it must have unzipped
 * to at least one CSV (checked again here, after MedicusBatchUnzipperDecrypter).
 */
public class MedicusBatchValidator extends SftpBatchValidator {

    @Override
    public boolean validateBatch(Batch incompleteBatch, Batch lastCompleteBatch, DbInstanceEds instanceConfiguration,
                                 DbConfiguration dbConfiguration, DataLayerI db) throws SftpValidationException {

        if (incompleteBatch.getBatchFiles().isEmpty()) {
            throw new SftpValidationException("Medicus batch " + incompleteBatch.getBatchIdentifier() + " has no files");
        }

        String tempDir = MedicusHelper.getTempBatchDir(instanceConfiguration, dbConfiguration, incompleteBatch);
        for (String odsCode : MedicusHelper.findZipsByOdsCode(incompleteBatch).keySet()) {
            File dir = MedicusHelper.getUnzippedDir(tempDir, odsCode);
            String[] files = dir.list();
            if (files == null || files.length == 0) {
                throw new SftpValidationException("No CSV files unzipped for " + odsCode + " in Medicus batch " + incompleteBatch.getBatchIdentifier());
            }
        }
        return true;
    }
}
