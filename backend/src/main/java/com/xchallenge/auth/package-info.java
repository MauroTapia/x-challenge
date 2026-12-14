/**
 * Auth module: register, login, refresh-token rotation, logout, JWT filter and security configuration.
 *
 * <p>Layout (constitution, rule III): {@code api} (controllers, DTOs) → {@code application} (services, the only
 * entry point for other modules) → {@code domain} (entities, rules) ← {@code infrastructure} (repositories).
 */
package com.xchallenge.auth;
