FROM eclipse-temurin:17-jdk
EXPOSE 8200
ADD target/bank-account-0.0.1-SNAPSHOT.jar /app/bank-account.jar
ENTRYPOINT [ "java", "-jar", "/app/bank-account.jar" ]