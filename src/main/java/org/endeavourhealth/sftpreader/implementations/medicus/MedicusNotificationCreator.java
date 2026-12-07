package org.endeavourhealth.sftpreader.implementations.medicus;

import org.endeavourhealth.sftpreader.implementations.SftpNotificationCreator;
import org.endeavourhealth.sftpreader.model.DataLayerI;
import org.endeavourhealth.sftpreader.model.db.BatchSplit;
import org.endeavourhealth.sftpreader.model.db.DbConfiguration;
import org.endeavourhealth.sftpreader.model.db.DbInstanceEds;

/**
 * the exchange body is the list of the practice's CSVs, which is what the MEDICUSCSV transform reads
 */
public class MedicusNotificationCreator extends SftpNotificationCreator {

    @Override
    public PayloadWrapper createNotificationMessage(String organisationId, DataLayerI db, DbInstanceEds instanceConfiguration,
                                                    DbConfiguration dbConfiguration, BatchSplit batchSplit) throws Exception {
        return super.createDefaultNotificationMessage(instanceConfiguration, dbConfiguration, db, batchSplit, "csv");
    }
}
