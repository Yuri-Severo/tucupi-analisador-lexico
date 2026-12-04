@echo off
REM ---------------------------------------------------------------------
REM demo.bat -- demonstracao OFFLINE no Windows (sem make, sem internet).
REM Usa o scanner ja gerado em gen\. Requer JDK 17+ no PATH.
REM ---------------------------------------------------------------------
chcp 65001 > nul
cd /d "%~dp0"
if exist out rmdir /s /q out
mkdir out
dir /s /b src\main\java\*.java src\test\java\*.java gen\*.java > out\fontes.txt
javac -encoding UTF-8 -d out @out\fontes.txt || goto :erro
echo.
echo ############ CASO ACEITO: exemplos\04_sintatico_valido.tcp ############
java -cp out br.edu.cesupa.tucupi.MainSintatico --tokens exemplos\04_sintatico_valido.tcp
echo.
echo ############ CASO REJEITADO: exemplos\05_sintatico_erro.tcp ############
java -cp out br.edu.cesupa.tucupi.MainSintatico --tokens exemplos\05_sintatico_erro.tcp
echo.
echo.
echo ############ ANALISADORES LL(1) E SLR(1): exemplos\06_requisitos_minimos.tcp ############
java -cp out br.edu.cesupa.tucupi.MainAnalisadores --resumo exemplos\06_requisitos_minimos.tcp
echo.
echo ############ AV2: TRES METODOS - entrada valida (provoca retrocesso) ############
java -cp out br.edu.cesupa.tucupi.MainTresMetodos exemplos\07_demo_backtracking.tcp
echo.
echo ############ AV2: TRES METODOS - entrada invalida (prefixo valido + token extra) ############
java -cp out br.edu.cesupa.tucupi.MainTresMetodos exemplos\08_demo_invalido.tcp
echo.
echo ############ AV2: comparacao em todas as entradas ############
java -cp out br.edu.cesupa.tucupi.MainTresMetodos --comparar --resumo testes\av2 testes\sintatico exemplos
echo.
echo ############ TESTES ############
java -cp out br.edu.cesupa.tucupi.TestesSintaticos testes\sintatico
java -cp out br.edu.cesupa.tucupi.TestesLL1SLR testes\sintatico
java -cp out br.edu.cesupa.tucupi.TestesAV2 testes\av2 testes\sintatico exemplos
goto :fim
:erro
echo Falha na compilacao. Verifique se o JDK 17+ esta instalado.
:fim
pause
