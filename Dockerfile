# syntax=docker/dockerfile:1

########################################
# Etapa 1 — build: compila el JAR con Maven
########################################
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app

# Copia primero el pom para cachear las dependencias (capa reutilizable
# mientras el pom no cambie; acelera builds sucesivos).
COPY pom.xml .
RUN mvn -q dependency:go-offline

# Copia el código y empaqueta. Se saltan los tests en la imagen:
# los tests corren en CI/local, no en el build de la imagen de despliegue.
COPY src ./src
RUN mvn -q clean package -DskipTests

########################################
# Etapa 2 — runtime: solo el JRE + el JAR
########################################
FROM eclipse-temurin:21-jre AS runtime
WORKDIR /app

# Usuario no-root por seguridad (no correr como root en el contenedor).
RUN groupadd --system appgroup && useradd --system --gid appgroup appuser

# Copia el JAR construido en la etapa anterior. El wildcard evita depender
# del nombre exacto del artefacto (artifactId-version.jar).
COPY --from=build /app/target/*.jar app.jar

# Virtual threads y ajustes de memoria los maneja la app / Spring; aquí
# solo exponemos el puerto y arrancamos.
EXPOSE 8080
USER appuser

ENTRYPOINT ["java", "-jar", "app.jar"]
