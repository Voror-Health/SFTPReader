package org.endeavourhealth.sftpreader.implementations.medicus;

import org.endeavourhealth.sftpreader.implementations.SftpPostSplitBatchValidator;
import org.endeavourhealth.sftpreader.model.DataLayerI;
import org.endeavourhealth.sftpreader.model.db.Batch;
import org.endeavourhealth.sftpreader.model.db.DbConfiguration;
import org.endeavourhealth.sftpreader.model.db.DbInstanceEds;

import java.time.LocalDateTime;

/**
 * as TPP: a batch for an earlier run date than the last complete one means data arrived out of order
 * (same-date batches, from late ZIPs, are fine)
 */
public class MedicusPostSplitBatchValidator extends SftpPostSplitBatchValidator {

    @Override
    public void validateBatchPostSplit(Batch incompleteBatch, Batch lastCompleteBatch, DbInstanceEds instanceConfiguration,
                                       DbConfiguration dbConfiguration, DataLayerI db) throws Exception {
        if (lastCompleteBatch != null) {
            checkForOutOfOrderBatches(incompleteBatch, lastCompleteBatch, dbConfiguration, db);
        }
    }

    @Override
    protected LocalDateTime parseBatchIdentifier(Batch batch) {
        return MedicusFilenameParser.parseBatchIdentifier(batch.getBatchIdentifier()).atStartOfDay();
    }
}
