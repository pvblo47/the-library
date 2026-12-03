/*
 * Copyright (c) 2026. Arquitectura de Sistemas, DISC, UCN, Antofagasta.
 */
package cl.ucn.disc.arqsist.library.model;

import java.util.List;

/**
 * One page of a list.
 *
 * @param items the items on this page
 * @param page the page number, starting at 1
 * @param size the requested page size
 * @param total the total number of items across all pages
 * @param <T> the item type
 */
public record Page<T>(List<T> items, int page, int size, long total) {
}
