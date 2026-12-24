pipeline {
    agent any

    parameters {
        choice(
            name: 'APP_ENV',
            choices: ['dev', 'test'],
            description: 'Окружение для сборки и проверки ByRent'
        )
    }

    environment {
        CONFIG_FILE = "config/${params.APP_ENV}.properties"
    }

    stages {
        stage('Checkout') {
            steps {
                checkout scm
            }
        }

        stage('Validate Environment') {
            steps {
                script {
                    def allowedEnvs = ['dev', 'test']
                    def selectedEnv = params.APP_ENV?.trim()

                    if (!selectedEnv || !allowedEnvs.contains(selectedEnv)) {
                        error("Неподдерживаемое окружение: '${params.APP_ENV}'. Разрешены только: ${allowedEnvs.join(', ')}")
                    }

                    def configPath = "config/${selectedEnv}.properties"
                    if (!fileExists(configPath)) {
                        error("Файл конфигурации не найден: ${configPath}")
                    }

                    env.CONFIG_FILE = configPath
                    echo "Выбрано окружение: ${selectedEnv}, конфигурация: ${env.CONFIG_FILE}"
                }
            }
        }

        stage('Build') {
            steps {
                bat "mvn -Dapp.config=\"${env.CONFIG_FILE}\" clean compile"
            }
        }

        stage('Static Analysis') {
            steps {
                bat "mvn -Dapp.config=\"${env.CONFIG_FILE}\" checkstyle:check"
            }
        }

        stage('Test') {
            steps {
                bat "mvn -Dapp.config=\"${env.CONFIG_FILE}\" test"
            }
        }

        stage('Package') {
            steps {
                bat "mvn -Dapp.config=\"${env.CONFIG_FILE}\" package -DskipTests"
            }
        }

        stage('Run Application') {
            steps {
                withCredentials([string(credentialsId: 'byrent-pass', variable: 'BYRENT_PASS')]) {
                    bat "java -Dapp.config=\"${env.CONFIG_FILE}\" -Dmetrics.port=0 -Dmetrics.autostop=true -jar target\\byrent-1.0-SNAPSHOT.jar"
            }
        }
        }
    }
}
