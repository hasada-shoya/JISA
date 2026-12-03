FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
# mvn package -DskipTests 実行後の JAR を渡すこと
COPY target/delivery-app-*.jar app.jar
EXPOSE 8084
ENTRYPOINT ["java", "-jar", "app.jar"]
