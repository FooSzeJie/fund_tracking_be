package com.Jayden.personal_finance_tracking_be.expense.entity;

/**
 * Controls how a GROUP expense participates in shared group settlements.
 * <ul>
 *   <li>{@link #SHARED}: Split among group members (equally or via explicit custom splits).</li>
 *   <li>{@link #SELF}: Paid solely by and for the payer (100% payer's own share, $0 owed by others).</li>
 * </ul>
 */
public enum ExpenseSplitMode {
    SHARED,
    SELF
}
