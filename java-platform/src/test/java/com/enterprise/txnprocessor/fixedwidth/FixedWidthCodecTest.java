package com.enterprise.txnprocessor.fixedwidth;

import static org.assertj.core.api.Assertions.assertThat;

import com.enterprise.txnprocessor.domain.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class FixedWidthCodecTest {

    @Test
    void signedDecimalOverpunchRoundTrip() {
        assertThat(CobolFormatting.formatSignedDecimal(new BigDecimal("-8500.00"), 13, 2))
                .isEqualTo("00000000085000p");
        assertThat(CobolFormatting.parseSignedDecimal("00000000085000p", 2))
                .isEqualByComparingTo("-8500.00");
        assertThat(CobolFormatting.parseSignedDecimal("00000002500000p", 2))
                .isEqualByComparingTo("-250000.00");
        assertThat(CobolFormatting.parseSignedDecimal("00000000000123y", 2))
                .isEqualByComparingTo("-12.39");
        // Mainframe EBCDIC overpunch compatibility
        assertThat(CobolFormatting.parseSignedDecimal("00000000000123}", 2))
                .isEqualByComparingTo("-12.30");
        assertThat(CobolFormatting.parseSignedDecimal("00000000000123J", 2))
                .isEqualByComparingTo("-12.31");
    }

    @Test
    void transactionRecordRoundTrip() {
        TransactionRecordCodec codec = new TransactionRecordCodec();
        String sample = "000000000120260331083015DEPACCT00000001            000000000500000USDWIRE DEPOSIT - CLIENT PAYMENT           OP0001  BR001     P   000001";
        TransactionRecord parsed = codec.parse(sample);
        assertThat(parsed.sequenceNum()).isEqualTo(1L);
        assertThat(parsed.type()).isEqualTo("DEP");
        assertThat(parsed.sourceAccount()).isEqualTo("ACCT00000001");
        assertThat(parsed.amount()).isEqualByComparingTo("5000.00");
        assertThat(parsed.status()).isEqualTo("P");
        assertThat(codec.format(parsed)).isEqualTo(sample);
    }

    @Test
    void accountRecordRoundTripWithNegativeBalance() {
        AccountRecordCodec codec = new AccountRecordCodec();
        String sample = "ACCT00000006VANGUARD TRADING LLC          CHKPAUSD00000004200000000000000085000p00000004317000000000000032000000004000000000450000000000002500000000000005000000095TRAD2021020520261231BR003";
        AccountRecord parsed = codec.parse(sample);
        assertThat(parsed.accountNum()).isEqualTo("ACCT00000006");
        assertThat(parsed.openingBalance()).isEqualByComparingTo("420000.00");
        assertThat(parsed.currentBalance()).isEqualByComparingTo("-8500.00");
        assertThat(parsed.riskWeight()).isEqualByComparingTo("0.95");
        assertThat(codec.format(parsed)).isEqualTo(sample);
    }

    @Test
    void journalErrorAndAuditRoundTrips() {
        JournalEntryCodec jrnCodec = new JournalEntryCodec();
        JournalEntry jrn = new JournalEntry(1, 2, "20260331", "083015",
                "SUSPENSE0001", "ACCT00000001", new BigDecimal("5000.00"),
                "PRI", "Deposit to customer account             ", "TXNPRC00", "P");
        assertThat(jrnCodec.parse(jrnCodec.format(jrn))).isEqualTo(jrn);

        ErrorRecordCodec errCodec = new ErrorRecordCodec();
        ErrorRecord err = new ErrorRecord(1, 48, "20261231", "212632", "E02", "E",
                "TXNPRC00", "Insufficient funds for transaction                ",
                "ACCT00000012", "            ", new BigDecimal("999999.00"), "WDR", "Y");
        assertThat(errCodec.parse(errCodec.format(err))).isEqualTo(err);

        AuditRecordCodec audCodec = new AuditRecordCodec();
        AuditRecord aud = new AuditRecord(1, "20261231", "212632", "TXNPRC00", "PRC", 5,
                "ACCT00000006", new BigDecimal("100.00"), new BigDecimal("10.00"),
                new BigDecimal("-90.00"), "OP0001  ",
                "Processed WDR transaction                         ",
                "0000000000000000", "2654638276000000", "F");
        assertThat(audCodec.parse(audCodec.format(aud))).isEqualTo(aud);
    }
}
