package ru.mirea.flowershop.security;

import ru.mirea.flowershop.dto.AuthDtos.CurrentUser;
import ru.mirea.flowershop.security.AccessTokens.Identity;

public record AuthPrincipal(Identity identity, CurrentUser user) {}
