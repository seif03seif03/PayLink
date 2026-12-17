package com.paylink.biller.integration;

import java.util.Set;

public interface BillerGatewayAdapter extends BillerGateway {

	Set<String> billerCodes();
}
