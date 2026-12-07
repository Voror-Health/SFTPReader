package org.endeavourhealth.sftpreader.implementations.medicus;

import org.endeavourhealth.sftpreader.implementations.SftpOrganisationHelper;
import org.endeavourhealth.sftpreader.model.DataLayerI;

/**
 * the extract carries no organisation names (the DDS service has the name)
 */
public class MedicusOrganisationHelper extends SftpOrganisationHelper {

    @Override
    public String findOrganisationNameFromOdsCode(DataLayerI db, String odsCode) {
        return null;
    }
}
