/**
 * Social module: follows (followers / following lists) and likes. Writes are idempotent.
 *
 * <p>Layout (constitution, rule III): {@code api} (controllers, DTOs) → {@code application} (services, the only
 * entry point for other modules) → {@code domain} (entities, rules) ← {@code infrastructure} (repositories).
 */
package com.xchallenge.social;
