package dev.minios.tgwsproxy.ui.screens

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.minios.tgwsproxy.R
import dev.minios.tgwsproxy.proxy.CfProxyDomains
import dev.minios.tgwsproxy.proxy.ProxyConfig
import dev.minios.tgwsproxy.ui.icons.TablerIcons
import dev.minios.tgwsproxy.ui.theme.tgSwitchColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    config: ProxyConfig,
    cfTestResult: String?,
    onConfigChange: (ProxyConfig) -> Unit,
    onExit: (ProxyConfig) -> Unit,
    onRegenerateSecret: () -> String,
    onCopySecret: (String) -> Unit,
    onTestCfProxy: () -> Unit,
    onAppearanceChange: (String, Boolean) -> Unit,
    onOpenLogs: () -> Unit,
) {
    var host by remember { mutableStateOf(config.host) }
    var port by remember { mutableStateOf(config.port.toString()) }
    var secret by remember { mutableStateOf(config.secret) }
    var dcRedirects by remember { mutableStateOf(config.dcRedirectsText()) }
    var cfEnabled by remember { mutableStateOf(config.cfProxyEnabled) }
    var cfPriority by remember { mutableStateOf(config.cfProxyPriority) }
    var cfFirst by remember { mutableStateOf(config.cfProxyFirst) }
    var autoOptimizeConnection by remember { mutableStateOf(config.autoOptimizeConnection) }
    var keepCpuAwake by remember { mutableStateOf(config.keepCpuAwake) }
    var preconnectWebSockets by remember { mutableStateOf(config.preconnectWebSockets) }
    var routeProbesEnabled by remember { mutableStateOf(config.routeProbesEnabled) }
    var cfDomainRefreshEnabled by remember { mutableStateOf(config.cfDomainRefreshEnabled) }
    var webSocketPingIntervalSeconds by remember {
        mutableIntStateOf(config.webSocketPingIntervalSeconds)
    }
    var showTrafficInNotification by remember { mutableStateOf(config.showTrafficInNotification) }
    var cfDomain by remember { mutableStateOf(config.customCfDomains().joinToString("\n")) }
    var useCfDomain by remember { mutableStateOf(config.customCfDomains().isNotEmpty()) }
    var workerDomains by remember { mutableStateOf(config.cfWorkerDomains.joinToString("\n")) }
    var cfSecure by remember { mutableStateOf(config.cfSecure) }
    var cfH2Media by remember { mutableStateOf(config.cfH2Media) }
    var fakeTlsDomain by remember { mutableStateOf(config.fakeTlsDomain) }
    var forceTestDc by remember { mutableStateOf(config.forceTestDc) }
    var proxyProtocol by remember { mutableStateOf(config.proxyProtocol) }
    var bufKb by remember { mutableStateOf((config.bufferSize / 1024).toString()) }
    var poolSize by remember { mutableStateOf(config.poolSize.toString()) }
    var showDetailedStats by remember { mutableStateOf(config.showDetailedStats) }
    var appTheme by remember { mutableStateOf(config.appTheme) }
    var dynamicColor by remember { mutableStateOf(config.dynamicColor) }
    var regenerateSecretDialogVisible by rememberSaveable { mutableStateOf(false) }
    var resetSettingsDialogVisible by rememberSaveable { mutableStateOf(false) }

    // Validation error states.
    var hostError by remember { mutableStateOf<String?>(null) }
    var portError by remember { mutableStateOf<String?>(null) }
    var secretError by remember { mutableStateOf<String?>(null) }
    var dcError by remember { mutableStateOf<String?>(null) }
    var cfDomainError by remember { mutableStateOf<String?>(null) }
    var bufferError by remember { mutableStateOf<String?>(null) }
    var poolError by remember { mutableStateOf<String?>(null) }
    var workerError by remember { mutableStateOf<String?>(null) }
    var fakeTlsError by remember { mutableStateOf<String?>(null) }

    val context = LocalContext.current

    fun currentConfig(updateErrors: Boolean): ProxyConfig? {
        var valid = true
        val hostVal = host.trim()
        val portVal = port.toIntOrNull()
        val secretVal = secret.trim()
        val parsedRedirects = ProxyConfig.parseDcRedirectsStrict(dcRedirects)
        val normalizedCfDomain = cfDomain.trim().lowercase()
        val parsedDomains = ProxyConfig.parseDomains(normalizedCfDomain)
        val parsedWorkers = ProxyConfig.parseDomains(workerDomains)
        val tlsDomain = fakeTlsDomain.trim().lowercase()
        val bufferKb = bufKb.toIntOrNull()
        val parsedPoolSize = poolSize.toIntOrNull()

        fun error(condition: Boolean, message: Int, update: (String?) -> Unit) {
            if (condition) valid = false
            if (updateErrors) update(if (condition) context.getString(message) else null)
        }

        error(!ProxyConfig.isValidAddress(hostVal), R.string.validation_host_format) {
            hostError = it
        }
        error(portVal == null || portVal !in 1..65535, R.string.validation_port_range) {
            portError = it
        }
        error(!secretVal.matches(Regex("^[0-9a-fA-F]{32}$")), R.string.validation_secret_format) {
            secretError = it
        }
        error(!autoOptimizeConnection && parsedRedirects == null, R.string.validation_dc_format) {
            dcError = it
        }
        error(
            !autoOptimizeConnection &&
                cfEnabled &&
                useCfDomain &&
                 parsedDomains.isNullOrEmpty(),
            R.string.validation_domain_format,
        ) {
            cfDomainError = it
        }
        error(parsedWorkers == null, R.string.validation_domain_list) { workerError = it }
        error(tlsDomain.isNotEmpty() && !CfProxyDomains.isValidDomain(tlsDomain),
            R.string.validation_domain_format) { fakeTlsError = it }
        error(
            !autoOptimizeConnection && (bufferKb == null || bufferKb !in 4..4096),
            R.string.validation_buffer_range,
        ) {
            bufferError = it
        }
        error(
            !autoOptimizeConnection && (parsedPoolSize == null || parsedPoolSize !in 0..16),
            R.string.validation_pool_range,
        ) {
            poolError = it
        }

        if (!valid) return null
        return ProxyConfig(
            host = hostVal,
            port = portVal!!,
            secret = secretVal,
            dcRedirects = parsedRedirects ?: config.dcRedirects,
            bufferSize = bufferKb?.takeIf { it in 4..4096 }?.times(1024) ?: config.bufferSize,
            poolSize = parsedPoolSize?.takeIf { it in 0..16 } ?: config.poolSize,
            cfProxyEnabled = cfEnabled,
            cfProxyPriority = cfPriority,
            cfProxyFirst = cfFirst,
            autoOptimizeConnection = autoOptimizeConnection,
            keepCpuAwake = keepCpuAwake,
            preconnectWebSockets = preconnectWebSockets,
            routeProbesEnabled = routeProbesEnabled,
            cfDomainRefreshEnabled = cfDomainRefreshEnabled,
            webSocketPingIntervalSeconds = webSocketPingIntervalSeconds,
            showTrafficInNotification = showTrafficInNotification,
            cfProxyDomains = if (useCfDomain) parsedDomains ?: config.customCfDomains() else emptyList(),
            cfWorkerDomains = parsedWorkers!!,
            cfSecure = cfSecure,
            cfH2Media = cfH2Media,
            fakeTlsDomain = tlsDomain,
            forceTestDc = forceTestDc,
            proxyProtocol = proxyProtocol,
            showDetailedStats = showDetailedStats,
            appTheme = appTheme,
            dynamicColor = dynamicColor,
        )
    }

    LaunchedEffect(
        host,
        port,
        secret,
        dcRedirects,
        cfEnabled,
        cfPriority,
        cfFirst,
        autoOptimizeConnection,
        keepCpuAwake,
        preconnectWebSockets,
        routeProbesEnabled,
        cfDomainRefreshEnabled,
        webSocketPingIntervalSeconds,
        showTrafficInNotification,
        cfDomain,
        useCfDomain,
        workerDomains,
        cfSecure,
        cfH2Media,
        fakeTlsDomain,
        forceTestDc,
        proxyProtocol,
        bufKb,
        poolSize,
        showDetailedStats,
        appTheme,
        dynamicColor,
    ) {
        kotlinx.coroutines.delay(350)
        currentConfig(updateErrors = true)?.let { updated ->
            if (updated != config) onConfigChange(updated)
        }
    }

    val finishSettings = {
        val updated = currentConfig(updateErrors = true)
        if (updated != null) onExit(updated)
    }
    BackHandler(onBack = finishSettings)

    if (resetSettingsDialogVisible) {
        AlertDialog(
            onDismissRequest = { resetSettingsDialogVisible = false },
            title = { Text(stringResource(R.string.settings_reset_title)) },
            text = { Text(stringResource(R.string.settings_reset_warning)) },
            confirmButton = {
                TextButton(onClick = {
                    val defaults = ProxyConfig(secret = config.secret)
                    autoOptimizeConnection = defaults.autoOptimizeConnection
                    cfEnabled = defaults.cfProxyEnabled
                    cfPriority = defaults.cfProxyPriority
                    cfFirst = defaults.cfProxyFirst
                    cfDomain = defaults.customCfDomains().joinToString("\n")
                    useCfDomain = defaults.customCfDomains().isNotEmpty()
                    workerDomains = defaults.cfWorkerDomains.joinToString("\n")
                    cfSecure = defaults.cfSecure
                    cfH2Media = defaults.cfH2Media
                    dcRedirects = defaults.dcRedirectsText()
                    forceTestDc = defaults.forceTestDc
                    bufKb = (defaults.bufferSize / 1024).toString()
                    poolSize = defaults.poolSize.toString()
                    keepCpuAwake = defaults.keepCpuAwake
                    preconnectWebSockets = defaults.preconnectWebSockets
                    webSocketPingIntervalSeconds = defaults.webSocketPingIntervalSeconds
                    routeProbesEnabled = defaults.routeProbesEnabled
                    cfDomainRefreshEnabled = defaults.cfDomainRefreshEnabled
                    cfDomainError = null
                    workerError = null
                    dcError = null
                    bufferError = null
                    poolError = null
                    resetSettingsDialogVisible = false
                }) {
                    Text(stringResource(R.string.settings_reset_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { resetSettingsDialogVisible = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (regenerateSecretDialogVisible) {
        AlertDialog(
            onDismissRequest = { regenerateSecretDialogVisible = false },
            title = { Text(stringResource(R.string.settings_regenerate_secret_title)) },
            text = { Text(stringResource(R.string.settings_regenerate_secret_warning)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        secret = onRegenerateSecret()
                        secretError = null
                        regenerateSecretDialogVisible = false
                    }
                ) {
                    Text(stringResource(R.string.settings_regenerate_secret_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { regenerateSecretDialogVisible = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = finishSettings) {
                        Icon(
                            TablerIcons.ArrowLeft,
                            contentDescription = stringResource(R.string.navigate_back),
                        )
                    }
                },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        titleContentColor = MaterialTheme.colorScheme.onPrimary,
                        navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
            )
        },
    ) { paddingValues ->
        Box(
            modifier = Modifier.fillMaxSize().padding(paddingValues),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier =
                    Modifier.widthIn(max = 640.dp)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SettingsSection(title = stringResource(R.string.settings_connection)) {
                    OutlinedTextField(
                        value = host,
                        onValueChange = {
                            host = it
                            hostError = null
                        },
                        label = { Text(stringResource(R.string.settings_host)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        isError = hostError != null,
                        supportingText = {
                            Text(hostError ?: stringResource(R.string.settings_host_desc))
                        },
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = port,
                        onValueChange = {
                            port = it
                            portError = null
                        },
                        label = { Text(stringResource(R.string.settings_port)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        isError = portError != null,
                        supportingText = portError?.let { { Text(it) } },
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = secret,
                        onValueChange = {
                            secret = it
                            secretError = null
                        },
                        label = { Text(stringResource(R.string.settings_secret)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        isError = secretError != null,
                        supportingText = {
                            Text(secretError ?: stringResource(R.string.settings_secret_desc))
                        },
                        trailingIcon = {
                            Row {
                                IconButton(
                                    onClick = { onCopySecret(secret.trim()) },
                                    enabled = secret.trim().matches(Regex("^[0-9a-fA-F]{32}$")),
                                ) {
                                    Icon(
                                        TablerIcons.Copy,
                                        contentDescription =
                                            stringResource(R.string.settings_copy_secret),
                                    )
                                }
                                IconButton(onClick = { regenerateSecretDialogVisible = true }) {
                                    Icon(
                                        TablerIcons.Refresh,
                                        contentDescription =
                                            stringResource(R.string.settings_regenerate_secret),
                                    )
                                }
                            }
                        },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = fakeTlsDomain,
                        onValueChange = {
                            fakeTlsDomain = it
                            fakeTlsError = null
                        },
                        label = { Text(stringResource(R.string.settings_fake_tls_domain)) },
                        supportingText = {
                            Text(fakeTlsError ?: stringResource(R.string.settings_fake_tls_domain_desc))
                        },
                        isError = fakeTlsError != null,
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_proxy_protocol),
                        description = stringResource(R.string.settings_proxy_protocol_desc),
                        checked = proxyProtocol,
                        onCheckedChange = { proxyProtocol = it },
                    )
                }
                SettingsSection(title = stringResource(R.string.settings_connection_options)) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_auto_optimize),
                        description = stringResource(R.string.settings_auto_optimize_desc),
                        checked = autoOptimizeConnection,
                        onCheckedChange = { autoOptimizeConnection = it },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.settings_apply_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )

                    if (!autoOptimizeConnection) {
                        Spacer(modifier = Modifier.height(16.dp))
                        SettingsSwitchRow(
                            title = stringResource(R.string.settings_cf_enable),
                            description = stringResource(R.string.settings_cf_enable_desc),
                            checked = cfEnabled,
                            onCheckedChange = { cfEnabled = it },
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    SettingsSubsectionTitle(text = stringResource(R.string.settings_cf_transport))
                    if (!autoOptimizeConnection && cfEnabled) {
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = stringResource(R.string.settings_route_priority),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            RouteOption(
                                selected = !cfFirst,
                                title = stringResource(R.string.settings_route_direct),
                                description =
                                    stringResource(
                                        if (cfPriority) R.string.settings_route_direct_desc
                                        else R.string.settings_route_direct_tcp_desc
                                    ),
                                onClick = { cfFirst = false },
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            RouteOption(
                                selected = cfFirst,
                                title = stringResource(R.string.settings_route_cf),
                                description = stringResource(R.string.settings_route_cf_desc),
                                onClick = { cfFirst = true },
                            )

                            if (!cfFirst) {
                                Spacer(modifier = Modifier.height(12.dp))
                                SettingsSwitchRow(
                                    title = stringResource(R.string.settings_cf_priority),
                                    description =
                                        stringResource(R.string.settings_cf_priority_desc),
                                    checked = cfPriority,
                                    onCheckedChange = { cfPriority = it },
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            SettingsSwitchRow(
                                title = stringResource(R.string.settings_cf_custom_domain),
                                description =
                                    stringResource(R.string.settings_cf_custom_domain_desc),
                                checked = useCfDomain,
                                onCheckedChange = { useCfDomain = it },
                            )

                            if (useCfDomain) {
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = cfDomain,
                                    onValueChange = {
                                        cfDomain = it
                                        cfDomainError = null
                                    },
                                    label = {
                                        Text(stringResource(R.string.settings_cf_domain_label))
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    minLines = 2,
                                    maxLines = 5,
                                    shape = RoundedCornerShape(14.dp),
                                    isError = cfDomainError != null,
                                    supportingText = cfDomainError?.let { { Text(it) } },
                                )
                            }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_cf_secure),
                        description = stringResource(R.string.settings_cf_secure_desc),
                        checked = cfSecure,
                        onCheckedChange = { cfSecure = it },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_h2_media),
                        description = stringResource(R.string.settings_h2_media_desc),
                        checked = cfH2Media,
                        onCheckedChange = { cfH2Media = it },
                        enabled = (autoOptimizeConnection || cfEnabled) && cfSecure && !forceTestDc,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = workerDomains,
                        onValueChange = {
                            workerDomains = it
                            workerError = null
                        },
                        label = { Text(stringResource(R.string.settings_worker_domains)) },
                        supportingText = {
                            Text(workerError ?: stringResource(R.string.settings_worker_domains_desc))
                        },
                        isError = workerError != null,
                        minLines = 2,
                        maxLines = 5,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    if (!autoOptimizeConnection && cfEnabled) {
                            Text(
                                text = stringResource(R.string.settings_cf_test_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(8.dp))

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onTestCfProxy,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors =
                                        ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary
                                        ),
                                ) {
                                    Icon(TablerIcons.Network, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.settings_cf_test))
                                }
                            }

                            cfTestResult?.let { result ->
                                Spacer(modifier = Modifier.height(8.dp))
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(20.dp),
                                    colors =
                                        CardDefaults.cardColors(
                                            containerColor =
                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                        ),
                                ) {
                                    Text(
                                        text = result,
                                        modifier = Modifier.padding(12.dp),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Direct WebSocket targets
                    SettingsSubsectionTitle(text = stringResource(R.string.settings_dc_section))
                    if (!autoOptimizeConnection) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.settings_dc_description),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = dcRedirects,
                            onValueChange = {
                                dcRedirects = it
                                dcError = null
                            },
                            label = { Text(stringResource(R.string.dc_ip_label)) },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 3,
                            maxLines = 6,
                            shape = RoundedCornerShape(14.dp),
                            placeholder = { Text(stringResource(R.string.settings_dc_hint)) },
                            isError = dcError != null,
                            supportingText = dcError?.let { { Text(it) } },
                        )

                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_force_test_dc),
                        description = stringResource(R.string.settings_force_test_dc_desc),
                        checked = forceTestDc,
                        onCheckedChange = { forceTestDc = it },
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    if (!autoOptimizeConnection) {
                        SettingsSubsectionTitle(
                            text = stringResource(R.string.settings_perf_section)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.settings_perf_description),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = bufKb,
                            onValueChange = {
                                bufKb = it
                                bufferError = null
                            },
                            label = { Text(stringResource(R.string.settings_buf_size)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(14.dp),
                            isError = bufferError != null,
                            supportingText = bufferError?.let { { Text(it) } },
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = poolSize,
                            onValueChange = {
                                poolSize = it
                                poolError = null
                            },
                            label = { Text(stringResource(R.string.settings_pool_size)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(14.dp),
                            isError = poolError != null,
                            supportingText = poolError?.let { { Text(it) } },
                        )
                    }
                }
                SettingsSection(title = stringResource(R.string.settings_background)) {
                    Text(
                        text = stringResource(R.string.settings_background_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_keep_cpu_awake),
                        description = stringResource(R.string.settings_keep_cpu_awake_desc),
                        checked = keepCpuAwake,
                        onCheckedChange = { keepCpuAwake = it },
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.settings_restore_proxy_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_preconnect_ws),
                        description = stringResource(R.string.settings_preconnect_ws_desc),
                        checked = preconnectWebSockets,
                        onCheckedChange = { preconnectWebSockets = it },
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = stringResource(R.string.settings_ws_ping_interval),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = stringResource(R.string.settings_ws_ping_interval_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val pingIntervals = listOf(30, 90, 180)
                    Column(modifier = Modifier.fillMaxWidth().selectableGroup()) {
                        pingIntervals.forEach { seconds ->
                            SettingsRadioRow(
                                selected = webSocketPingIntervalSeconds == seconds,
                                label = stringResource(R.string.settings_seconds_short, seconds),
                                onClick = { webSocketPingIntervalSeconds = seconds },
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_route_probes),
                        description = stringResource(R.string.settings_route_probes_desc),
                        checked = routeProbesEnabled,
                        onCheckedChange = { routeProbesEnabled = it },
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_cf_refresh),
                        description = stringResource(R.string.settings_cf_refresh_desc),
                        checked = cfDomainRefreshEnabled,
                        onCheckedChange = { cfDomainRefreshEnabled = it },
                    )
                }
                SettingsSection(title = stringResource(R.string.settings_interface)) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_notification_traffic),
                        description = stringResource(R.string.settings_notification_traffic_desc),
                        checked = showTrafficInNotification,
                        onCheckedChange = { showTrafficInNotification = it },
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_detailed_stats),
                        description = stringResource(R.string.settings_detailed_stats_desc),
                        checked = showDetailedStats,
                        onCheckedChange = { showDetailedStats = it },
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                    SettingsSubsectionTitle(text = stringResource(R.string.settings_theme))
                    Spacer(modifier = Modifier.height(8.dp))
                    val themeOptions =
                        listOf(
                            "system" to stringResource(R.string.settings_theme_system),
                            "light" to stringResource(R.string.settings_theme_light),
                            "dark" to stringResource(R.string.settings_theme_dark),
                        )
                    Column(modifier = Modifier.fillMaxWidth().selectableGroup()) {
                        themeOptions.forEach { (value, label) ->
                            SettingsRadioRow(
                                selected = appTheme == value,
                                label = label,
                                onClick = {
                                    appTheme = value
                                    onAppearanceChange(value, dynamicColor)
                                },
                            )
                        }
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Spacer(modifier = Modifier.height(12.dp))
                        SettingsSwitchRow(
                            title = stringResource(R.string.settings_dynamic_color),
                            description = stringResource(R.string.settings_dynamic_color_desc),
                            checked = dynamicColor,
                            onCheckedChange = {
                                dynamicColor = it
                                onAppearanceChange(appTheme, it)
                            },
                        )
                    }
                }
                SettingsSection(title = stringResource(R.string.settings_support)) {
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(role = Role.Button, onClick = onOpenLogs)
                                .heightIn(min = 48.dp)
                                .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            TablerIcons.Receipt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_connection_log),
                                modifier = Modifier.fillMaxWidth(),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.settings_connection_log_desc),
                                modifier = Modifier.fillMaxWidth(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            TablerIcons.ArrowLeft,
                            contentDescription = null,
                            modifier = Modifier.rotate(180f),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { resetSettingsDialogVisible = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(stringResource(R.string.settings_reset_title))
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SettingsSubsectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
internal fun SettingsSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .toggleable(
                    value = checked,
                    enabled = enabled,
                    role = Role.Switch,
                    onValueChange = onCheckedChange,
                )
                .heightIn(min = 48.dp)
                .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f),
            )
            Switch(checked = checked, onCheckedChange = null, enabled = enabled, colors = tgSwitchColors())
        }
        Text(
            text = description,
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.38f),
        )
    }
}

@Composable
private fun SettingsRadioRow(selected: Boolean, label: String, onClick: () -> Unit) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .heightIn(min = 48.dp)
                .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
private fun RouteOption(
    selected: Boolean,
    title: String,
    description: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color =
            if (selected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainer,
        border =
            if (selected) {
                androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
            } else {
                null
            },
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = null)
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
