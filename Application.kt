// Application.kt — Ktor Patient Portal Backend
// DPDPA TEST REPOSITORY — Deliberately seeded violations. Do not deploy.

package com.securehealth.test

import io.ktor.server.application.*
import io.ktor.server.routing.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction
import java.io.File
import java.util.logging.Logger
import io.ktor.client.*
import io.ktor.client.request.*
import io.ktor.client.engine.cio.*

val log: Logger = Logger.getLogger("PatientApp")

// VIOLATION K1: DB credentials hardcoded (Section 8)
const val DB_URL      = "jdbc:postgresql://localhost:5432/patients"
const val DB_USER     = "postgres"
const val DB_PASSWORD = "postgres123"

// VIOLATION K2: Third-party API key hardcoded (Section 8)
const val ANALYTICS_TOKEN = "Bearer analytics-secret-token-4477"

// ─── Data model ───────────────────────────────────────────────────────────────

@Serializable
data class PatientRequest(
    val name: String,
    val aadhaarNumber: String,   // VIOLATION K3: Aadhaar accepted in plain request body (Section 8)
    val panNumber: String,       // VIOLATION K3: PAN accepted in plain request body (Section 8)
    val dateOfBirth: String,
    val phone: String,
    val email: String,
    val medicalHistory: String,
    // VIOLATION K4: no consentAccepted field in request DTO — consent never captured (Section 6)
)

// ─── DB Table ─────────────────────────────────────────────────────────────────

object Patients : Table("patients") {
    val id            = integer("id").autoIncrement()
    val aadhaarNumber = varchar("aadhaar_number", 12) // VIOLATION K5: stored plaintext (Section 8)
    val panNumber     = varchar("pan_number", 10)     // VIOLATION K5: stored plaintext (Section 8)
    val name          = varchar("name", 128)
    val dob           = varchar("dob", 16)
    val phone         = varchar("phone", 16)
    val email         = varchar("email", 128)
    val medicalHistory = text("medical_history")
    val consentGiven  = bool("consent_given").default(true) // VIOLATION K4: default true, no notice (Section 6)
    // VIOLATION K6: No created_at / deleted_at — no retention enforcement (Section 8(7))
    override val primaryKey = PrimaryKey(id)
}

// ─── Application ─────────────────────────────────────────────────────────────

fun main() {
    // VIOLATION K1: credentials in plain code
    Database.connect(DB_URL, driver = "org.postgresql.Driver", user = DB_USER, password = DB_PASSWORD)

    embeddedServer(Netty, port = 8080) {
        install(ContentNegotiation) { json() }
        routing {

            // ── Register ──────────────────────────────────────────────────────
            post("/register") {
                val req = call.receive<PatientRequest>()

                // VIOLATION K7: No age check — minors register freely (Section 9)
                // VIOLATION K4: consent hardcoded to true
                // VIOLATION K8: Full request body written to plaintext file log (Section 8)
                File("app.log").appendText("REGISTER: $req\n")

                transaction {
                    Patients.insert {
                        it[aadhaarNumber] = req.aadhaarNumber
                        it[panNumber]     = req.panNumber
                        it[name]          = req.name
                        it[dob]           = req.dateOfBirth
                        it[phone]         = req.phone
                        it[email]         = req.email
                        it[medicalHistory]= req.medicalHistory
                        it[consentGiven]  = true // VIOLATION K4
                    }
                }

                // VIOLATION K9: Full object echoed back including Aadhaar/PAN in response (Section 8)
                call.respond(req)
            }

            // ── Get patient — no auth ─────────────────────────────────────────
            // VIOLATION K10: No authentication guard — any caller retrieves any record (Section 8)
            get("/patient/{id}") {
                val id = call.parameters["id"]!!.toInt()
                val patient = transaction {
                    Patients.select { Patients.id eq id }.firstOrNull()
                }
                if (patient == null) {
                    call.respond(mapOf("error" to "not found"))
                    return@get
                }
                // VIOLATION K11: Returns raw row including Aadhaar/PAN/medical history (Section 8)
                call.respond(mapOf(
                    "aadhaar"  to patient[Patients.aadhaarNumber],
                    "pan"      to patient[Patients.panNumber],
                    "name"     to patient[Patients.name],
                    "history"  to patient[Patients.medicalHistory]
                ))
            }

            // ── Analytics sync ───────────────────────────────────────────────
            post("/sync-analytics") {
                // VIOLATION K12: All patient records forwarded to analytics without consent (Section 6,7)
                val all = transaction {
                    Patients.selectAll().map {
                        mapOf("aadhaar" to it[Patients.aadhaarNumber], "phone" to it[Patients.phone])
                    }
                }
                val client = HttpClient(CIO)
                // VIOLATION K13: Cross-border transfer to US analytics — undisclosed (DPDP Rules 2025)
                client.post("https://analytics.us-west.example.com/ingest") {
                    header("Authorization", ANALYTICS_TOKEN)
                    setBody(Json.encodeToString(kotlinx.serialization.serializer(), all))
                }
                call.respond(mapOf("synced" to all.size))
            }

            // ── Delete — no identity check ────────────────────────────────────
            // VIOLATION K14: No ownership verification before deletion (Sections 11–14)
            delete("/patient/{id}") {
                val id = call.parameters["id"]!!.toInt()
                transaction { Patients.deleteWhere { Patients.id eq id } }
                // VIOLATION K15: No audit log for deletion (Section 8)
                call.respond(mapOf("deleted" to true))
            }

            // ── Bulk export — unauthenticated ─────────────────────────────────
            // VIOLATION K16: Unauthenticated bulk export of all patient records (Section 8)
            get("/export") {
                val all = transaction {
                    Patients.selectAll().map {
                        mapOf(
                            "aadhaar" to it[Patients.aadhaarNumber],
                            "pan"     to it[Patients.panNumber],
                            "name"    to it[Patients.name],
                            "email"   to it[Patients.email]
                        )
                    }
                }
                call.respond(all)
            }
        }
    }.start(wait = true)
}

// VIOLATION K17: No grievance route anywhere in app (Section 13)
// VIOLATION K18: No breach notification coroutine/service (Section 8(6))
// VIOLATION K19: No Aadhaar masking / tokenisation at any layer (Section 8)
// VIOLATION K20: Cookie/session handling absent — no Secure flags if sessions added later (Section 8)
