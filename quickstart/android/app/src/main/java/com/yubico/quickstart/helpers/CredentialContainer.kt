package com.yubico.quickstart.helpers

import android.app.Activity
import android.app.AlertDialog
import android.content.DialogInterface
import android.security.keystore.UserNotAuthenticatedException
import android.text.InputType
import android.util.Base64.NO_PADDING
import android.util.Base64.NO_WRAP
import android.util.Base64.URL_SAFE
import android.util.Base64.encodeToString
import android.widget.EditText
import com.yubico.quickstart.helpers.Operation.CreateOperation
import com.yubico.quickstart.helpers.Operation.GetInfoOperation
import com.yubico.quickstart.helpers.Operation.GetOperation
import com.yubico.quickstart.helpers.Operation.GetPivInfoOperation
import com.yubico.quickstart.helpers.Operation.GetUvTokenOperation
import com.yubico.quickstart.helpers.Operation.GetWithUvOperation
import com.yubico.yubikit.android.YubiKitManager
import com.yubico.yubikit.android.transport.nfc.NfcConfiguration
import com.yubico.yubikit.android.transport.nfc.NfcNotAvailable
import com.yubico.yubikit.android.transport.nfc.NfcYubiKeyDevice
import com.yubico.yubikit.android.transport.usb.UsbConfiguration
import com.yubico.yubikit.android.transport.usb.UsbYubiKeyDevice
import com.yubico.yubikit.core.Version
import com.yubico.yubikit.core.YubiKeyDevice
import com.yubico.yubikit.core.application.SessionVersionOverride
import com.yubico.yubikit.core.fido.CtapException
import com.yubico.yubikit.core.smartcard.SmartCardConnection
import com.yubico.yubikit.core.util.Callback
import com.yubico.yubikit.fido.client.MultipleAssertionsAvailable
import com.yubico.yubikit.fido.client.WebAuthnClient
import com.yubico.yubikit.fido.client.clientdata.ClientDataProvider
import com.yubico.yubikit.fido.ctap.ClientPin
import com.yubico.yubikit.fido.ctap.CredentialManagement
import com.yubico.yubikit.fido.ctap.Ctap2Session
import com.yubico.yubikit.fido.ctap.PinUvAuthProtocolV2
import com.yubico.yubikit.fido.webauthn.PublicKeyCredential
import com.yubico.yubikit.fido.webauthn.PublicKeyCredentialCreationOptions
import com.yubico.yubikit.fido.webauthn.PublicKeyCredentialDescriptor
import com.yubico.yubikit.fido.webauthn.PublicKeyCredentialParameters
import com.yubico.yubikit.fido.webauthn.PublicKeyCredentialRequestOptions
import com.yubico.yubikit.management.DeviceInfo
import com.yubico.yubikit.management.ManagementSession
import com.yubico.yubikit.piv.PivSession
import kotlinx.coroutines.Dispatchers
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlin.time.TimeSource.Monotonic.ValueTimeMark
import com.yubico.quickstart.logging.YOLOLogger.Companion as Log

interface Pinless

sealed class Operation(
    open val failure: (Throwable) -> Unit,
) {
    abstract operator fun invoke(
        device: YubiKeyDevice,
        pin: String?,
    )

    class GetUvTokenOperation(
        val rpId: String,
        val success: (serialNumber: Int, token: ByteArray) -> Unit,
        override val failure: (Throwable) -> Unit,
    ) : Operation(failure) {
        override operator fun invoke(
            device: YubiKeyDevice,
            pin: String?,
        ) {
            if (pin.isNullOrEmpty()) {
                failure(
                    UserNotAuthenticatedException("User did enter empty pin.")
                )

                return
            }

            val connection = device.openConnection(SmartCardConnection::class.java)
            try {
                val session = Ctap2Session(connection)
                val clientPin = ClientPin(session, PinUvAuthProtocolV2())
                val token = clientPin.getPinToken(
                    pin.toCharArray(),
                    ClientPin.PIN_PERMISSION_PCMR,
                    null
                )

                val management = ManagementSession(connection)
                val serialNumber = management.deviceInfo.serialNumber

                // print blinded token as debug message. Remember: Never print tokens in production.
                Log.d(tagForLog, "Token for device $serialNumber created: ${token.size * "•"}.")
                success(serialNumber ?: -1, token)
            } catch (th: Throwable) {
                Log.e(tagForLog, "Couldn't create a session.", th)
                failure(th)
            } finally {
                connection.close()
            }
        }
    }

    class GetInfoOperation(
        val success: (Information) -> Unit,
        override val failure: (Throwable) -> Unit,
    ) : Operation(failure), Pinless {
        data class Information(
            val device: DeviceInformation,
            val session: SessionInformation,
        ) {
            data class DeviceInformation(
                val enabledCapabilities: Int?,
                val autoEjectTimeout: Short?,
                val challengeResponseTimeout: Byte?,
                val deviceFlags: Int?,
                val nfcRestricted: Boolean?,
                val serialNumber: Int,
                val deviceVersion: String,
                val deviceVersionQualifier: String,
                val formFactor: String,
                val supportedCapabilities: Int,
                val isLocked: Boolean,
                val isFips: Boolean,
                val isSky: Boolean,
                val partNumber: String,
                val fipsCapable: Int,
                val fipsApproved: Int,
                val pinComplexity: Boolean,
                val resetBlocked: Int,
                val fpsVersion: String,
                val stmVersion: String,
            )

            data class SessionInformation(
                val versions: List<String>,
                val extensions: List<String>,
                val aaguid: ByteArray,
                val maxMsgSize: Int,
                val options: Map<String, Any?>,
                val pinUvAuthProtocols: List<Int>,
                val maxCredentialCountInList: Int?,
                val maxCredentialIdLength: Int?,
                val transports: List<String>,
                val algorithms: List<PublicKeyCredentialParameters>,
                val maxSerializedLargeBlobArray: Int,
                val forcePinChange: Boolean,
                val minPinLength: Int,
                val firmwareVersion: Int?,
                val maxCredBlobLength: Int,
                val maxRpidsForSetMinPinLength: Int,
                val preferredPlatformUvAttempts: Int?,
                val uvModality: Int,
                val certifications: Map<String, Any>,
                val remainingDiscoverableCredentials: Int?,
                val vendorPrototypeConfigCommands: List<Int>?,
                val attestationFormats: List<String>,
                val uvCountSinceLastPinEntry: Int?,
                val longTouchForReset: Boolean,
                val encIdentifier: ByteArray?,
                val transportsForReset: List<String>,
                val pinComplexityPolicy: Boolean?,
                val pinComplexityPolicyUrl: ByteArray?,
                val maxPinLength: Int,
                val authenticatorConfigCommands: List<Int>?,
            )
        }

        override operator fun invoke(device: YubiKeyDevice, pin: String?) {
            val connection = device.openConnection(SmartCardConnection::class.java)
            try {
                val session = Ctap2Session(connection)
                val sessionInfo = session.info

                val management = ManagementSession(connection)
                val deviceInfo = management.deviceInfo

                success(
                    Information(
                        device = deviceInfo.toDeviceInformation(device),
                        session = sessionInfo.toSessionInformation(),
                    )
                )
            } catch (th: Throwable) {
                failure(th)
            } finally {
                connection.close()
            }
        }
    }

    data class CreateOperation(
        val options: PublicKeyCredentialCreationOptions,
        val success: (PublicKeyCredential) -> Unit,
        override val failure: (Throwable) -> Unit,
    ) : Operation(failure) {
        override operator fun invoke(device: YubiKeyDevice, pin: String?) {

            val connection = device.openConnection(SmartCardConnection::class.java)

            val client = WebAuthnClient.create(connection, listOf(), null)
            val domain = options.rp.id ?: ""

            val clientJson: ByteArray =
                getClientOptions(
                    type = "webauthn.create",
                    origin = domain,
                    challenge =
                        encodeToString(
                            options.challenge,
                            NO_PADDING or NO_WRAP or URL_SAFE,
                        ),
                )

            val enterprise = null
            val state = null

            try {
                val result: PublicKeyCredential =
                    client.makeCredential(
                        ClientDataProvider.fromClientDataJson(clientJson),
                        options,
                        domain,
                        pin?.toCharArray(),
                        enterprise,
                        state,
                    )
                client.close()

                Log.i(tagForLog, "Done, created $result.")
                success(result)
            } catch (ctap: CtapException) {
                Log.e(tagForLog, "Protocol exception: '${ctap.ctapError.toHumanReadable()}'.", ctap)
                failure(ctap)
            } catch (th: Throwable) {
                Log.e(tagForLog, "Unexpected error: '${th.message}'.", th)
                failure(th)
            } finally {
                connection.close()
            }
        }
    }

    data class GetOperation(
        val activity: Activity,
        val options: PublicKeyCredentialRequestOptions,
        val success: (credential: PublicKeyCredential) -> Unit,
        override val failure: (Throwable) -> Unit,
    ) : Operation(failure) {
        override operator fun invoke(device: YubiKeyDevice, pin: String?) {
            val connection = device.openConnection(SmartCardConnection::class.java)
            val client = WebAuthnClient.create(connection, listOf(), null)

            val domain = options.rpId ?: ""
            val clientDataJson =
                getClientOptions(
                    type = "webauthn.get",
                    origin = domain,
                    challenge =
                        encodeToString(
                            options.challenge,
                            NO_PADDING or NO_WRAP or URL_SAFE,
                        ),
                )
            val enterprise = null
            try {
                val result =
                    client.getAssertion(
                        ClientDataProvider.fromClientDataJson(clientDataJson),
                        options,
                        domain,
                        pin?.toCharArray(),
                        enterprise,
                    )

                client.close()

                Log.i(tagForLog, "Done, got $result.")
                success(result)
            } catch (ctap: CtapException) {
                Log.e(tagForLog, "Protocol exception: '${ctap.ctapError.toHumanReadable()}'.", ctap)
                failure(ctap)
            } catch (multiple: MultipleAssertionsAvailable) {
                Log.i(tagForLog, "Found several assertions. User selection needed.")
                requestSelection(device, pin, multiple)
            } catch (th: Throwable) {
                Log.e(tagForLog, "Unexpected error: '${th.message}'.", th)
                failure(th)
            }
        }

        private fun requestSelection(
            device: YubiKeyDevice,
            pin: String?,
            multiple: MultipleAssertionsAvailable,
        ) {
            askForCredentialSelection(
                multiple,
                success = { credential ->
                    GetOperation(
                        activity = activity,
                        options = PublicKeyCredentialRequestOptions(
                            options.challenge,
                            options.timeout,
                            options.rpId,
                            mutableListOf(
                                PublicKeyCredentialDescriptor(
                                    "public-key",
                                    credential.rawId,
                                    null,
                                ),
                            ),
                            options.userVerification,
                            options.extensions
                        ),
                        success,
                        failure,
                    ).invoke(
                        device = device,
                        pin = pin
                    )
                },
                failure = {
                    failure(Throwable("Credential not selected."))
                },
            )
        }

        private fun askForCredentialSelection(
            available: MultipleAssertionsAvailable,
            success: (PublicKeyCredential) -> Unit,
            failure: () -> Unit,
        ) {
            Dispatchers.Main.dispatch(EmptyCoroutineContext) {
                val items = available.users.map { it.displayName }.toTypedArray()
                val listener =
                    DialogInterface.OnClickListener { dialog, which ->
                        val credential = available.select(which)
                        Log.i(tagForLog, "credential selected: $credential")
                        dialog?.dismiss()

                        success(credential)
                    }

                AlertDialog.Builder(activity)
                    .setTitle("Select Credential")
                    .setItems(items, listener)
                    .setNegativeButton(android.R.string.cancel) { dialog, which ->
                        Log.i(tagForLog, "No user selected.")
                        dialog.dismiss()
                        failure()
                    }
                    .show()
            }
        }
    }

    data class GetWithUvOperation(
        val token: ByteArray,
        val success: (credentials: List<CredentialManagement.CredentialData>) -> Unit,
        override val failure: (Throwable) -> Unit,
    ) : Operation(failure), Pinless {
        override operator fun invoke(device: YubiKeyDevice, pin: String?) {

            val connection = device.openConnection(SmartCardConnection::class.java)
            try {
                val session = Ctap2Session(connection)
                val management = CredentialManagement(
                    session,
                    PinUvAuthProtocolV2(),
                    token
                )

                val credentials = management.enumerateRps().flatMap { rp ->
                    management.enumerateCredentials(
                        rp.rpIdHash
                    )
                }

                success(credentials)
            } catch (th: Throwable) {
                failure(th)
            } finally {
                connection.close()
            }
        }
    }

    class GetPivInfoOperation(
        val success: (Information) -> Unit,
        override val failure: (Throwable) -> Unit,
    ) : Operation(failure), Pinless {
        companion object {
            var overwritten = false
        }

        data class Information(
            val version: String,
            val versionOverride: Boolean,
            val serialNumber: String,
            val managementKeyMetadataKeyType: String,
            val managementKeyMetadataTouchPolicy: String,
            val managementKeyMetadataIsDefaultValue: Boolean,
            val managementKeyTypeValue: String,
            val managementKeyTypeCipherName: String,
            val managementKeyTypeKeyLength: Int,
            val managementKeyTypeChallengeLength: Int,
            val pinAttempts: Int,
            val pinMetadataDefaultValue: Boolean,
            val pinMetadataTotalAttempts: Int,
            val pinMetadataAttemptsRemaining: Int,
            val pukMetadataDefaultValue: Boolean,
            val pukMetadataTotalAttempts: Int,
            val pukMetadataAttemptsRemaining: Int,
        )

        override fun invoke(device: YubiKeyDevice, pin: String?) {
            val connection = device.openConnection(SmartCardConnection::class.java)
            try {
                val piv = PivSession(connection)

                val originalVersion = piv.version
                if (originalVersion.isLessThan(1, 0, 0)) {
                    Log.i("PIV", "Overriding debug versions")
                    overwritten = true
                    SessionVersionOverride.set(
                        Version(6, 6, 6)
                    )
                }

                val info = piv.toInformation(overwritten)

                if (overwritten) {
                    overwritten = false
                    SessionVersionOverride.set(originalVersion)
                }

                success(info)
            } catch (th: Throwable) {
                failure(th)
            } finally {
                connection.close()
            }
        }
    }
}

private fun PivSession.toInformation(overwritten: Boolean) = GetPivInfoOperation.Information(
    version = version.toString(),
    versionOverride = overwritten,
    serialNumber = serialNumber.toString(),
    managementKeyMetadataKeyType = managementKeyMetadata.keyType.name,
    managementKeyMetadataTouchPolicy = managementKeyMetadata.touchPolicy.name,
    managementKeyMetadataIsDefaultValue = managementKeyMetadata.isDefaultValue(),
    managementKeyTypeValue = managementKeyType.name,
    managementKeyTypeCipherName = managementKeyType.cipherName,
    managementKeyTypeKeyLength = managementKeyType.keyLength,
    managementKeyTypeChallengeLength = managementKeyType.challengeLength,
    pinAttempts = pinAttempts,
    pinMetadataDefaultValue = pinMetadata.isDefaultValue(),
    pinMetadataTotalAttempts = pinMetadata.totalAttempts,
    pinMetadataAttemptsRemaining = pinMetadata.attemptsRemaining,
    pukMetadataDefaultValue = pukMetadata.isDefaultValue(),
    pukMetadataTotalAttempts = pukMetadata.totalAttempts,
    pukMetadataAttemptsRemaining = pukMetadata.attemptsRemaining,
)

private data class LastPin(
    val pin: String,
    val timestamp: ValueTimeMark,
)

private const val tagForLog = "Credentials"

class CredentialContainer(
    val activity: Activity,
) {
    private val manager: YubiKitManager = YubiKitManager(activity)

    private val usbListener: Callback<UsbYubiKeyDevice> =
        Callback { device ->
            deviceConnected(device)
        }

    private val nfcListener: Callback<NfcYubiKeyDevice> =
        Callback { device ->
            deviceConnected(device)
        }

    private fun startDiscoveries() {
        manager.startUsbDiscovery(
            UsbConfiguration().handlePermissions(true),
            usbListener,
        )

        try {
            manager.startNfcDiscovery(
                NfcConfiguration().timeout(60_000),
                activity,
                nfcListener,
            )
        } catch (e: NfcNotAvailable) {
            Log.e(tagForLog, "No NFC, ignoring.", e)
        }
    }

    private fun stopDiscoveries() {
        manager.stopNfcDiscovery(activity)
        manager.stopUsbDiscovery()
    }

    private var lastOperation: Operation? = null

    private var lastPinUsed: LastPin? = null

    fun create(
        options: PublicKeyCredentialCreationOptions,
        successCallback: (PublicKeyCredential) -> Unit,
        failureCallback: (Throwable) -> Unit,
    ) {
        Log.i(tagForLog, "yubico create implementation called.")

        startDiscoveries()

        lastOperation =
            CreateOperation(
                options = options,
                success = {
                    stopDiscoveries()
                    successCallback(it)
                },
                failure = {
                    lastPinUsed = null
                    stopDiscoveries()
                    failureCallback(it)
                }
            )
    }

    fun getInfo(
        failureCallback: (Throwable) -> Unit = { Log.e(tagForLog, "NO INFO", it) },
        successCallback: (GetInfoOperation.Information) -> Unit,
    ) {
        Log.i(tagForLog, "yubico getinfo implementation called.")
        startDiscoveries()

        lastOperation =
            GetInfoOperation(
                success = {
                    stopDiscoveries()
                    successCallback(it)
                },
                failure = {
                    lastPinUsed = null
                    stopDiscoveries()
                    failureCallback(it)
                }
            )
    }

    fun getPiv(
        failureCallback: (Throwable) -> Unit = { Log.e(tagForLog, "NO INFO", it) },
        successCallback: (GetPivInfoOperation.Information) -> Unit,
    ) {
        Log.i(tagForLog, "yubico getpiv called.")
        startDiscoveries()

        lastOperation =
            GetPivInfoOperation(
                success = {
                    stopDiscoveries()
                    successCallback(it)
                },
                failure = {
                    lastPinUsed = null
                    stopDiscoveries()
                    failureCallback(it)
                }
            )
    }

    fun getPpuatToken(
        rpId: String,
        failureCallback: (Throwable) -> Unit = { Log.e(tagForLog, "NO INFO", it) },
        successCallback: (serialNumber: Int, token: ByteArray) -> Unit,
    ) {
        Log.i(tagForLog, "yubico ppuat creation called.")
        startDiscoveries()

        lastOperation =
            GetUvTokenOperation(
                rpId = rpId,
                success = { serialNumber, token ->
                    stopDiscoveries()
                    successCallback(serialNumber, token)
                },
                failure = {
                    lastPinUsed = null
                    stopDiscoveries()
                    failureCallback(it)
                }
            )
    }

    fun getCredentialsWithUvToken(
        token: ByteArray,
        failureCallback: (Throwable) -> Unit = { Log.e(tagForLog, "NO INFO", it) },
        successCallback: (List<CredentialManagement.CredentialData>) -> Unit,
    ) {
        Log.i(tagForLog, "yubico credentials with uv called.")
        startDiscoveries()

        lastOperation =
            GetWithUvOperation(
                token = token,
                success = {
                    stopDiscoveries()
                    successCallback(it)
                },
                failure = {
                    stopDiscoveries()
                    failureCallback(it)
                }
            )
    }

    fun get(
        options: PublicKeyCredentialRequestOptions,
        successCallback: (credential: PublicKeyCredential) -> Unit,
        failureCallback: (Throwable) -> Unit,
    ) {
        Log.i(tagForLog, "yubico get implementation called.")

        startDiscoveries()

        lastOperation =
            GetOperation(
                activity = activity,
                options = options,
                success = {
                    stopDiscoveries()
                    successCallback(it)
                },
                failure = {
                    lastPinUsed = null
                    stopDiscoveries()
                    failureCallback(it)
                },
            )
    }

    private fun askForPin(
        operation: Operation,
        device: YubiKeyDevice,
    ) {
        requestPin { providedPin ->
            if (providedPin != null) {
                operation(device, providedPin)
            } else {
                operation.failure(
                    UserNotAuthenticatedException(
                        "User did enter empty pin.",
                    ),
                )
            }
        }
    }

    private fun deviceConnected(device: YubiKeyDevice) {
        lastOperation?.let { operation ->
            if (operation is Pinless) {
                operation(device, null)
            } else {
                askForPin(operation, device)
            }
        }
    }

    private fun requestPin(callback: (String?) -> Unit) {
        if (lastPinUsed != null &&
            (lastPinUsed!!.timestamp + 60.seconds).hasNotPassedNow()
        ) {
            lastPinUsed = lastPinUsed!!.copy(timestamp = TimeSource.Monotonic.markNow())
            callback(lastPinUsed?.pin)
            return
        }

        Dispatchers.Main.dispatch(EmptyCoroutineContext) {

            val pinEdit =
                EditText(activity).apply {
                    hint = "Enter your PIN"
                    maxLines = 1
                    minLines = 1
                    inputType =
                        InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                }

            val dialog =
                AlertDialog.Builder(activity)
                    .setTitle("Please enter your PIN.")
                    .setView(pinEdit)
                    .setPositiveButton(android.R.string.ok) { dialog, which ->
                        Log.i(tagForLog, "PIN entered.")
                        dialog.dismiss()
                        lastPinUsed = LastPin(
                            pin = pinEdit.text.toString(),
                            timestamp = TimeSource.Monotonic.markNow()
                        )
                        callback(pinEdit.text.toString())
                    }
                    .setNegativeButton(android.R.string.cancel) { dialog, which ->
                        Log.i(tagForLog, "PIN entry cancelled.")
                        dialog.dismiss()
                        callback(null)
                    }.show()

            pinEdit.setOnEditorActionListener { v, actionId, event ->
                dialog.dismiss()
                callback(v.text.toString())
                true
            }
        }
    }
}

private fun DeviceInfo.toDeviceInformation(device: YubiKeyDevice): GetInfoOperation.Information.DeviceInformation =
    GetInfoOperation.Information.DeviceInformation(
        serialNumber = serialNumber ?: -1,
        deviceVersion = version.toString(),
        deviceVersionQualifier = versionQualifier.toString(),
        formFactor = formFactor.name,
        supportedCapabilities = getSupportedCapabilities(device.transport),
        isLocked = isLocked,
        isFips = isFips,
        isSky = isSky,
        partNumber = partNumber ?: "",
        fipsCapable = fipsCapable,
        fipsApproved = fipsApproved,
        pinComplexity = pinComplexity,
        resetBlocked = resetBlocked,
        fpsVersion = fpsVersion?.toString() ?: "-1",
        stmVersion = stmVersion?.toString() ?: "-1",
        enabledCapabilities = config.getEnabledCapabilities(device.transport),
        autoEjectTimeout = config.autoEjectTimeout,
        challengeResponseTimeout = config.challengeResponseTimeout,
        deviceFlags = config.deviceFlags,
        nfcRestricted = config.nfcRestricted,
    )

private fun Ctap2Session.InfoData.toSessionInformation(): GetInfoOperation.Information.SessionInformation =
    GetInfoOperation.Information.SessionInformation(
        versions = versions,
        extensions = extensions,
        aaguid = aaguid,
        maxMsgSize = maxMsgSize,
        options = options,
        pinUvAuthProtocols = pinUvAuthProtocols,
        maxCredentialCountInList = maxCredentialCountInList,
        maxCredentialIdLength = maxCredentialIdLength,
        transports = transports,
        algorithms = algorithms,
        maxSerializedLargeBlobArray = maxSerializedLargeBlobArray,
        forcePinChange = forcePinChange,
        minPinLength = minPinLength,
        firmwareVersion = firmwareVersion,
        maxCredBlobLength = maxCredBlobLength,
        maxRpidsForSetMinPinLength = maxRpidsForSetMinPinLength,
        preferredPlatformUvAttempts = preferredPlatformUvAttempts,
        uvModality = uvModality,
        certifications = certifications,
        remainingDiscoverableCredentials = remainingDiscoverableCredentials,
        vendorPrototypeConfigCommands = vendorPrototypeConfigCommands,
        attestationFormats = attestationFormats,
        uvCountSinceLastPinEntry = uvCountSinceLastPinEntry,
        longTouchForReset = longTouchForReset,
        encIdentifier = encIdentifier,
        transportsForReset = transportsForReset,
        pinComplexityPolicy = pinComplexityPolicy,
        pinComplexityPolicyUrl = pinComplexityPolicyUrl,
        maxPinLength = maxPinLength,
        authenticatorConfigCommands = authenticatorConfigCommands,
    )

private fun Byte.toHumanReadable(): String =
    CtapException::class.java.declaredFields.filter {
        it.name.startsWith("ERR_")
    }.firstOrNull { constant ->
        (constant.get(null) as Byte) == this
    }?.name
        ?: "Unknown CTAP ERROR"


fun getClientOptions(
    type: String,
    challenge: String,
    origin: String,
) = "{\"type\":\"$type\",\"challenge\":\"$challenge\",\"origin\":\"https://$origin\"}"
    .toByteArray()
