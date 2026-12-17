package com.paylink.biller.reconciliation;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

@Component
public class SettlementFileParser {

	private static final String HEADER =
			"payment_reference,biller_reference,amount,status";

	public List<SettlementRow> parse(String fileContent) {
		if (fileContent == null || fileContent.isBlank()) {
			throw new MalformedSettlementFileException("Settlement file is empty");
		}
		try (BufferedReader reader = new BufferedReader(new StringReader(fileContent))) {
			String header = reader.readLine();
			if (header == null || !normalizeHeader(header).equals(HEADER)) {
				throw new MalformedSettlementFileException("Settlement file has an invalid header");
			}
			return parseRows(reader);
		} catch (IOException exception) {
			throw new MalformedSettlementFileException("Unable to read settlement file", exception);
		}
	}

	private List<SettlementRow> parseRows(BufferedReader reader) throws IOException {
		List<SettlementRow> rows = new ArrayList<>();
		Set<String> paymentReferences = new HashSet<>();
		String line;
		int lineNumber = 1;
		while ((line = reader.readLine()) != null) {
			lineNumber++;
			if (line.isBlank()) {
				continue;
			}
			String[] columns = line.split(",", -1);
			if (columns.length != 4) {
				throw new MalformedSettlementFileException(
						"Settlement line " + lineNumber + " must contain exactly four columns");
			}
			try {
				SettlementRow row = new SettlementRow(
						columns[0].trim(),
						columns[1].trim(),
						new BigDecimal(columns[2].trim()),
						SettlementStatus.parse(columns[3]));
				if (!paymentReferences.add(row.paymentReference())) {
					throw new MalformedSettlementFileException(
							"Settlement file contains duplicate payment reference at line " + lineNumber);
				}
				rows.add(row);
			} catch (NumberFormatException exception) {
				throw new MalformedSettlementFileException(
						"Settlement line " + lineNumber + " has an invalid amount",
						exception);
			}
		}
		return List.copyOf(rows);
	}

	private String normalizeHeader(String header) {
		String normalized = header.trim().toLowerCase(java.util.Locale.ROOT);
		return normalized.startsWith("\uFEFF") ? normalized.substring(1) : normalized;
	}
}
