# ---------- Etapa 1: build ----------
FROM eclipse-temurin:21-jdk AS build

WORKDIR /app

# 1) Copia só o que define as dependências. Enquanto pom.xml e o wrapper
#    não mudarem, esta camada fica em cache e o build na Render é mais rápido.
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN chmod +x mvnw \
    && ./mvnw -B -q dependency:go-offline

# 2) Copia o código e gera o .jar (testes rodam no CI, não aqui).
COPY src src
RUN ./mvnw -B -q clean package -DskipTests

# ---------- Etapa 2: execução ----------
FROM eclipse-temurin:21-jre

WORKDIR /app

# Executa a aplicação sem privilégios de root.
RUN groupadd --system simul \
    && useradd --system --gid simul --no-create-home simul

COPY --from=build /app/target/*.jar app.jar

USER simul

EXPOSE 8080

# A instância gratuita da Render tem 512 MB de RAM: limita o heap a uma
# fração da memória do container para evitar que o processo seja encerrado
# por falta de memória. Pode ser ajustado pela variável JAVA_OPTS.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC"

# Fuso da JVM igual ao do SIMUL: as datas de criação e atualização gravadas
# pelas entidades usam o relógio padrão da JVM, que no container seria UTC
# (3 horas à frente dos horários de coleta). Fica fora do JAVA_OPTS para não
# se perder se essa variável for redefinida na Render.
ENTRYPOINT ["sh", "-c", "exec java -Duser.timezone=${SIMUL_TIME_ZONE:-America/Sao_Paulo} $JAVA_OPTS -jar app.jar"]
