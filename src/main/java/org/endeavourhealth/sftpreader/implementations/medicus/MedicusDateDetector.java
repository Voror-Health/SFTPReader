package org.endeavourhealth.sftpreader.implementations.medicus;

import org.endeavourhealth.sftpreader.implementations.SftpBatchDateDetector;
import org.endeavourhealth.sftpreader.model.DataLayerI;
import org.endeavourhealth.sftpreader.model.db.Batch;
import org.endeavourhealth.sftpreader.model.db.DbConfiguration;
import org.endeavourhealth.sftpreader.model.db.DbInstanceEds;

import java.util.Date;

/**
 * The run date in the ZIP name is all Medicus gives: it is both the extract date and the cutoff
 * (Medicus compares against the previous day's extract; runs are overnight).
 */
public class MedicusDateDetector extends SftpBatchDateDetector {

    @Override
    public Date detectExtractDate(Batch batch, DataLayerI db, DbInstanceEds instanceConfiguration, DbConfiguration dbConfiguration) {
        return java.sql.Timestamp.valueOf(MedicusFilenameParser.parseBatchIdentifier(batch.getBatchIdentifier()).atStartOfDay());
    }

    @Override
    public Date detectExtractCutoff(Batch batch, DataLayerI db, DbInstanceEds instanceConfiguration, DbConfiguration dbConfiguration) {
        return detectExtractDate(batch, db, instanceConfiguration, dbConfiguration);
    }
}
