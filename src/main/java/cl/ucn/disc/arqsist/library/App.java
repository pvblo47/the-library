/*
 * Copyright (c) 2026. Arquitectura de Sistemas, DISC, UCN, Antofagasta.
 */
package cl.ucn.disc.arqsist.library;

import cl.ucn.disc.arqsist.library.controller.BookController;
import cl.ucn.disc.arqsist.library.controller.LoanController;
import cl.ucn.disc.arqsist.library.controller.MemberController;
import cl.ucn.disc.arqsist.library.controller.ReservationController;
import cl.ucn.disc.arqsist.library.dao.BookDao;
import cl.ucn.disc.arqsist.library.dao.LoanDao;
import cl.ucn.disc.arqsist.library.dao.MemberDao;
import cl.ucn.disc.arqsist.library.dao.ReservationDao;
import cl.ucn.disc.arqsist.library.dao.OrmLiteBookDao;
import cl.ucn.disc.arqsist.library.dao.OrmLiteLoanDao;
import cl.ucn.disc.arqsist.library.dao.OrmLiteMemberDao;
import cl.ucn.disc.arqsist.library.dao.OrmLiteReservationDao;
import cl.ucn.disc.arqsist.library.db.Database;
import cl.ucn.disc.arqsist.library.grpc.MemberGrpcService;
import cl.ucn.disc.arqsist.library.service.BookService;
import cl.ucn.disc.arqsist.library.service.LoanService;
import cl.ucn.disc.arqsist.library.service.MemberService;
import cl.ucn.disc.arqsist.library.service.NotFoundException;
import cl.ucn.disc.arqsist.library.service.ReservationService;
import com.fasterxml.jackson.databind.SerializationFeature;
import io.grpc.Server;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import io.javalin.Javalin;
import io.javalin.http.staticfiles.Location;
import io.javalin.json.JavalinJackson;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.InetSocketAddress;
import java.time.Clock;
import java.time.ZoneId;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** Wires the library services and starts the REST and member gRPC servers. */
public final class App {

    /** Logger for database initialization, application wiring, and server startup. */
    private static final Logger log = LoggerFactory.getLogger(App.class);

    /** Maximum time to wait for running gRPC calls during shutdown, in seconds. */
    private static final long STOP_TIMEOUT_SECONDS = 5;

    /**
     * Components that production needs to start both transports.
     *
     * @param web configured REST server
     * @param members member service also used by the REST member controller
     */
    private record Components(Javalin web, MemberService members) {}

    /** Creates the application entry point; initialization is performed by {@link #main(String[])}. */
    public App() {
    }

    /**
     * Starts REST on port 7070 and gRPC on GRPC_BIND_HOST (loopback by default).
     * DB_PATH selects the SQLite file. When absent, the Stage 4 DB_URL
     * setting takes precedence over the default database.db file.
     *
     * @param args command-line arguments, not used
     * @throws Exception if database initialization or server startup fails
     */
    public static void main(String[] args) throws Exception {
        String path = System.getenv("DB_PATH");
        String jdbcUrl = path == null
                ? System.getenv().getOrDefault("DB_URL", "jdbc:sqlite:database.db")
                : "jdbc:sqlite:" + path;
        String bindHost = System.getenv().getOrDefault("GRPC_BIND_HOST", MemberGrpcService.HOST);
        // JDBC options may contain credentials. Log only the SQLite file path.
        String databasePath = jdbcUrl.startsWith("jdbc:sqlite:")
                ? jdbcUrl.substring("jdbc:sqlite:".length()).split("[?#]", 2)[0]
                : "[configured database]";
        log.info("Opening database at {}", databasePath);
        Database db = new Database(jdbcUrl);
        log.info("Seeding empty database tables");
        db.seedIfEmpty();

        Clock clock = Clock.system(ZoneId.of("America/Santiago"));
        Components components = wire(db, clock);
        Javalin app = components.web();
        log.info("starting the member gRPC server on {}:{}", bindHost, MemberGrpcService.PORT);
        Server memberServer = NettyServerBuilder
                .forAddress(new InetSocketAddress(bindHost, MemberGrpcService.PORT))
                .addService(new MemberGrpcService(components.members()))
                .build()
                .start();
        // Register the hook now: a later start failure must not leave the server running.
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            log.info("stopping the gRPC server");
            stop(memberServer);
        }));
        try {
            log.info("Starting the library server on port 7070");
            app.start(7070);
        } catch (RuntimeException | Error e) {
            stop(memberServer);
            throw e;
        }
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            log.info("stopping the web server");
            app.stop();
        }));
        log.info("Library server started on port {}", app.port());
    }

    /**
     * Stop a gRPC server and wait for the running calls to end.
     *
     * @param server the server to stop
     */
    private static void stop(Server server) {
        // shutdown refuses new calls and lets the running calls end.
        server.shutdown();
        try {
            if (!server.awaitTermination(STOP_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                // The calls did not end in time: cancel them.
                server.shutdownNow();
            }
        } catch (InterruptedException e) {
            server.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Wires an unstarted server using the supplied database and clock. Production and HTTP
     * integration tests share this configuration; this method does not seed or close the database.
     *
     * @param db database whose connection source is shared by all DAO adapters
     * @param clock clock used by both lending services
     * @return the configured server, ready to start
     * @throws RuntimeException if DAO creation or server configuration fails
     */
    static Javalin create(Database db, Clock clock) {
        return wire(db, clock).web();
    }

    /**
     * Creates the REST application and exposes its member service for gRPC registration.
     *
     * @param db database shared by all DAO adapters
     * @param clock clock for lending and reservation dates
     * @return the unstarted web server and its member service
     */
    private static Components wire(Database db, Clock clock) {
        log.info("Creating DAO adapters with a shared database connection source");
        BookDao bookDao = new OrmLiteBookDao(db.connectionSource());
        MemberDao memberDao = new OrmLiteMemberDao(db.connectionSource());
        LoanDao loanDao = new OrmLiteLoanDao(db.connectionSource());
        ReservationDao reservationDao = new OrmLiteReservationDao(db.connectionSource());

        log.info("Creating services with clock zone {}", clock.getZone());
        BookService bookService = new BookService(bookDao);
        MemberService memberService = new MemberService(memberDao);
        LoanService loanService = new LoanService(loanDao, memberDao, bookService, clock);
        ReservationService reservationService = new ReservationService(reservationDao, memberDao, loanDao,
                bookService, clock);

        log.info("Creating service-backed controllers");
        BookController bookController = new BookController(bookService);
        MemberController memberController = new MemberController(memberService);
        LoanController loanController = new LoanController(loanService);
        ReservationController reservationController = new ReservationController(reservationService);

        log.info("Configuring JSON dates, static files, exception handlers, and routes");
        Javalin web = Javalin.create(config -> {
            config.jsonMapper(new JavalinJackson().updateMapper(mapper ->
                    mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)));
            config.staticFiles.add(staticFiles -> {
                staticFiles.hostedPath = "/";
                staticFiles.directory = "/public";
                staticFiles.location = Location.CLASSPATH;
            });
            config.routes.exception(NotFoundException.class, (e, ctx) ->
                    ctx.status(404).json(Map.of("error", e.getMessage())));
            config.routes.exception(IllegalArgumentException.class, (e, ctx) ->
                    ctx.status(400).json(Map.of("error", e.getMessage())));
            config.routes.exception(IllegalStateException.class, (e, ctx) ->
                    ctx.status(409).json(Map.of("error", e.getMessage())));
            bookController.register(config);
            memberController.register(config);
            loanController.register(config);
            reservationController.register(config);
        });
        return new Components(web, memberService);
    }
}
