package lab;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** ./gradlew bootRun, then open http://localhost:8080 */
@SpringBootApplication
public class LabApp {
    public static void main(String[] args) {
        SpringApplication.run(LabApp.class, args);
    }
}
