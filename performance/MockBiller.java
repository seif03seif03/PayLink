import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;

public class MockBiller {
	public static void main(String[] args) throws Exception {
		var server = HttpServer.create(new InetSocketAddress(8081), 1024);
		server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
		server.createContext("/v1/payments", exchange -> {
			exchange.getRequestBody().readAllBytes();
			byte[] body = "{\"status\":\"COMPLETED\",\"billerReference\":\"load-bill\"}"
					.getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().set("Content-Type", "application/json");
			exchange.sendResponseHeaders(200, body.length);
			try (var output = exchange.getResponseBody()) { output.write(body); }
		});
		server.start();
	}
}
