package com.gymdesk.identity.api;

/** Sign-in result: the authenticated user and a bearer token. */
public record LoginResponse(UserDto user, String token) {
}
