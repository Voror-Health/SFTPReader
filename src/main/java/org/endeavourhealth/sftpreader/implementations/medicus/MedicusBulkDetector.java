package org.endeavourhealth.sftpreader.implementations.medicus;

import com.google.common.base.Strings;
import org.apache.commons.io.FilenameUtils;
import org.endeavourhealth.sftpreader.implementations.SftpBulkDetector;
import org.endeavourhealth.sftpreader.model.DataLayerI;
import org.endeavourhealth.sftpreader.model.db.Batch;
import org.endeavourhealth.sftpreader.model.db.BatchSplit;
import org.endeavourhealth.sftpreader.model.db.DbConfiguration;
import org.endeavourhealth.sftpreader.model.db.DbInstanceEds;

/**
 * Medicus says which extracts are full: the ZIP name starts "full-" (the first extract for a practice,
 * or after the extract definition changes).
 */
public class MedicusBulkDetector extends SftpBulkDetector {

    @Override
    public boolean isBulkExtract(Batch batch, BatchSplit batchSplit, DataLayerI db,
                                 DbInstanceEds instanceConfiguration, DbConfiguration dbConfiguration) throws Exception {
        MedicusFilenameParser.RawFile raw = MedicusHelper.findZipsByOdsCode(batch).get(batchSplit.getOrganisationId());
        return raw != null && raw.full;
    }

    /**
     * true if the practice's patient or coded-entry file has any rows
     */
    @Override
    public boolean hasPatientData(Batch batch, BatchSplit batchSplit, DataLayerI db,
                                  DbInstanceEds instanceConfiguration, DbConfiguration dbConfiguration) throws Exception {
        String dir = FilenameUtils.concat(instanceConfiguration.getSharedStoragePath(), dbConfiguration.getLocalRootPath());
        dir = FilenameUtils.concat(dir, batchSplit.getLocalRelativePath());
        String ods = batchSplit.getOrganisationId();
        for (String table : new String[]{MedicusConstants.TABLE_PATIENT, MedicusConstants.TABLE_CODED_ENTRY}) {
            String path = FilenameUtils.concat(dir, ods + "-" + table + ".csv");
            if (!Strings.isNullOrEmpty(path)
                    && org.endeavourhealth.common.utility.FileHelper.fileExists(path)
                    && !isFileEmpty(path, MedicusConstants.CSV_FORMAT)) {
                return true;
            }
        }
        return false;
    }
}
