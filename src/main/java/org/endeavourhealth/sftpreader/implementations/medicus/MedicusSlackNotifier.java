package org.endeavourhealth.sftpreader.implementations.medicus;

import org.endeavourhealth.sftpreader.implementations.SftpSlackNotifier;
import org.endeavourhealth.sftpreader.model.db.Batch;

public class MedicusSlackNotifier extends SftpSlackNotifier {

    @Override
    public String getCompleteBatchMessageSuffix(Batch completeBatch) {
        return getDefaultBatchMessageSuffix(completeBatch);
    }
}
