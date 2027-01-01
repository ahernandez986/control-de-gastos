package io.github.ahernandez986.gastos.ingestion.domain;

public enum Status {

	/** It waits for the person, and it is in no total. */
	PENDING,

	/** It has its movement, which the person may have deleted later. */
	RECORDED,

	/** The person did not want it. It stays 30 days, so that a resend does not bring it back. */
	DISCARDED

}
