/**
 * Timeline module: home timeline, fan-out on read with keyset pagination.
 *
 * <p>Layout (constitution, rule III): {@code api} (controllers, DTOs) → {@code application} (services, the only
 * entry point for other modules) → {@code domain} (entities, rules) ← {@code infrastructure} (repositories).
 */
package com.xchallenge.timeline;
