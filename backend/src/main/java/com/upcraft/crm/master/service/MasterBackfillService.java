package com.upcraft.crm.master.service;

/**
 * Gives every existing workspace the system items it lacks (workspaces created before a list existed, or a list added
 * by a later migration). Safe to run any number of times and from several instances at once.
 */
public interface MasterBackfillService {

    /**
     * Visits every active workspace and seeds what is missing, one transaction per workspace. A failure in one
     * workspace is logged and does not stop the others.
     *
     * @return how many workspaces failed; 0 when all were handled
     */
    int backfillAllBusinesses();
}
