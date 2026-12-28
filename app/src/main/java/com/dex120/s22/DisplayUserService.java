// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 hangothanhh

package com.dex120.s22;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.content.Context;

/** Shizuku instantiates this binder in a non-daemon user service. */
public final class DisplayUserService extends Binder {
    private static final String DESCRIPTOR = "com.dex120.s22.IDisplayControls";
    private static final int APPLY = IBinder.FIRST_CALL_TRANSACTION;
    private static final int DESTROY = 16777115; // Reserved Shizuku UserService destroy transaction.
    private final int appUid;

    public DisplayUserService(Context context) {
        appUid = context.getApplicationInfo().uid;
        attachInterface(null, DESCRIPTOR);
    }

    @Override
    protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
        if (code == DESTROY) {
            System.exit(0);
            return true;
        }
        if (code != APPLY) return super.onTransact(code, data, reply, flags);
        if (Binder.getCallingUid() != appUid) throw new SecurityException("Unexpected client UID");
        data.enforceInterface(DESCRIPTOR);
        DisplayAction action = DisplayAction.valueOf(data.readString());
        String[] command = action.arguments(data.readInt(), data.readString());
        RootShell.Result result = RootShell.execArgs(command);
        reply.writeNoException();
        reply.writeInt(result.exitCode);
        reply.writeString(result.stdout);
        reply.writeString(result.stderr);
        return true;
    }

    static RootShell.Result apply(IBinder binder, DisplayAction action, int displayId, String value)
            throws RemoteException {
        Parcel data = Parcel.obtain(), reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            data.writeString(action.name());
            data.writeInt(displayId);
            data.writeString(value);
            if (!binder.transact(APPLY, data, reply, 0)) throw new RemoteException("Dịch vụ không nhận lệnh");
            reply.readException();
            return new RootShell.Result(reply.readInt(), reply.readString(), reply.readString());
        } finally {
            data.recycle();
            reply.recycle();
        }
    }
}
