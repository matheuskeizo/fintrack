# syntax=docker/dockerfile:1

# build
FROM maven:3.10-eclipse-temurin-25 AS build
WORKDIR /build

COPY pom.xml ./
COPY src ./src

# cache do ~/.m2 pra não baixar tudo a cada build; os testes rodam no CI, não aqui
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -Dmaven.test.skip=true package

# imagem final, só com o JRE
FROM eclipse-temurin:25-jre AS runtime
WORKDIR /app

# usuário comum, não root
RUN groupadd --system fintrack && useradd --system --gid fintrack --no-create-home fintrack

COPY --from=build /build/target/fintrack-*.jar /app/app.jar

USER fintrack
EXPOSE 8080

# a JVM respeita o limite de memória do container
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
