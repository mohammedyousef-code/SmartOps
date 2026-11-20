package com.smartops.ticketservice.domain;

/** Actions du cycle de vie (hors assignation, qui a son propre endpoint). */
public enum TicketAction { ACCEPT, REJECT, HOLD, RESUME, RESOLVE, CONFIRM, REOPEN, CANCEL }
