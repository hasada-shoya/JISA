FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN apk add --no-cache postgresql-client
# mvn package -DskipTests 実行後の JAR を渡すこと
COPY target/order-info-*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
