package com.google.android.auth;

import android.accounts.Account;
import android.os.Bundle;

// The two calls we need of microG's token service. Name and numbers must match microG's own file.
interface IAuthManagerService {
    Bundle clearToken(String token, in Bundle extras) = 1;
    Bundle getTokenWithAccount(in Account account, String scope, in Bundle extras) = 4;
}
