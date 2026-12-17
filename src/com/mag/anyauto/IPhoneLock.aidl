package com.mag.anyauto;

// KeyguardManager runs in the phone app, in the user profile that started the car session.
interface IPhoneLock {
    boolean securelyLocked();
}
