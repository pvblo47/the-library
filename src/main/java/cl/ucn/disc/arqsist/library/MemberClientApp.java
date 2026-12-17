/*
 * Copyright (c) 2026. Arquitectura de Sistemas, DISC, UCN, Antofagasta.
 */
package cl.ucn.disc.arqsist.library;
import cl.ucn.disc.arqsist.library.grpc.MemberClient;
import cl.ucn.disc.arqsist.library.grpc.MemberGrpcService;
import cl.ucn.disc.arqsist.library.model.Member;
import cl.ucn.disc.arqsist.library.service.NotFoundException;
import io.grpc.StatusRuntimeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
/**
 * The main class of the member gRPC client.
 */
public final class MemberClientApp {
    /**
     * The logger.
     */
    private static final Logger log = LoggerFactory.getLogger(MemberClientApp.class);
    /**
     * Lists members from GRPC_TARGET_HOST (loopback by default), then looks up the requested IDs.
     * Exit with code 1 when a call fails.
     *
     * @param args the member IDs to read
     */
    public static void main(String[] args) {
        String targetHost = System.getenv().getOrDefault("GRPC_TARGET_HOST", MemberGrpcService.HOST);
        log.info("Connecting to the member gRPC server at {}:{}", targetHost, MemberGrpcService.PORT);
        // try-with-resources closes the channel before a catch block runs.
        try (MemberClient client = new MemberClient(targetHost, MemberGrpcService.PORT)) {
            // List every member that the server has.
            for (Member member : client.findAll()) {
                log.info("member {}: {} <{}>", member.getId(), member.getName(), member.getEmail());
            }
            // Then read the members whose IDs arrive as arguments.
            for (String arg : args) {
                Member member = client.findById(Integer.parseInt(arg));
                log.info("member {}: {} <{}>", member.getId(), member.getName(), member.getEmail());
            }
        } catch (NotFoundException e) {
            log.error("member not found: {}", e.getMessage());
            System.exit(1);
        } catch (IllegalArgumentException e) {
            // A non-numeric argument (NumberFormatException) or INVALID_ARGUMENT from the server.
            log.error("invalid argument: {}", e.getMessage());
            System.exit(1);
        } catch (StatusRuntimeException e) {
            // For example UNAVAILABLE when the server is not running.
            log.error("the gRPC call failed: {}", e.getStatus());
            System.exit(1);
        }
    }
}
