/*
 * Copyright (c) 2026. Arquitectura de Sistemas, DISC, UCN, Antofagasta.
 */
package cl.ucn.disc.arqsist.library.dao;

import cl.ucn.disc.arqsist.library.model.Book;

import java.util.List;

/**
 * DAO contract for the Book entity.
 * Entity-specific queries can be added here without exposing ORMLite.
 */
public interface BookDao extends CrudDao<Book> {

    /**
     * Reads a slice of the catalog in ascending ID order.
     *
     * @param offset number of books to skip
     * @param limit maximum number of books to read
     * @return the matching slice, possibly empty
     */
    List<Book> listPage(long offset, int limit);

    /**
     * Counts all books in the catalog.
     *
     * @return the total number of books
     */
    long count();
}
