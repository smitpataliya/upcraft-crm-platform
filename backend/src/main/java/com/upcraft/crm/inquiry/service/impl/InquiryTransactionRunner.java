package com.upcraft.crm.inquiry.service.impl;

import java.util.function.Supplier;

import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.exception.ConflictException;

/**
 * Runs inquiry work in one transaction bound to the workspace (the request filter bound it). A write that loses an
 * optimistic-lock race becomes the 409 the editor expects. Several services share it so none repeats the template
 * set-up.
 */
@Component
public class InquiryTransactionRunner {

    private final TransactionTemplate readOnlyTransactionTemplate;
    private final TransactionTemplate writeTransactionTemplate;

    /**
     * Creates the runner.
     *
     * @param platformTransactionManager the tenant-aware transaction manager
     */
    public InquiryTransactionRunner(PlatformTransactionManager platformTransactionManager) {
        this.readOnlyTransactionTemplate = new TransactionTemplate(platformTransactionManager);
        this.readOnlyTransactionTemplate.setReadOnly(true);
        this.writeTransactionTemplate = new TransactionTemplate(platformTransactionManager);
    }

    /**
     * Runs a read in one read-only transaction.
     *
     * @param inquiryRead the read
     * @param <ResultType> what the read returns
     * @return the result
     */
    public <ResultType> ResultType runReadOnly(Supplier<ResultType> inquiryRead) {
        return readOnlyTransactionTemplate.execute(transactionStatus -> inquiryRead.get());
    }

    /**
     * Runs a change in one write transaction and turns a lost optimistic-lock race into 409
     * {@code INQUIRY_VERSION_CONFLICT}.
     *
     * @param inquiryChange the change
     * @param <ResultType> what the change returns
     * @return the result
     */
    public <ResultType> ResultType runWrite(Supplier<ResultType> inquiryChange) {
        try {
            return writeTransactionTemplate.execute(transactionStatus -> inquiryChange.get());
        } catch (ObjectOptimisticLockingFailureException lostRace) {
            throw new ConflictException(ErrorCode.INQUIRY_VERSION_CONFLICT, "Inquiry changed concurrently");
        }
    }
}
