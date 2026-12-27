# 📡 API Reference - Netis WF2409E

This document describes the API endpoints used by the Netis Router Controller application.

## Base URL
```
http://192.168.1.1/
```

## Authentication

### Login
**Endpoint**: `POST /cgi-bin-igd/netcore_set.cgi`

**Request**:
```json
{
  "method": "login",
  "username": "admin",
  "password": "your_password"
}
```

**Response**:
```json
{
  "code": 0,
  "msg": "success",
  "token": "session_token_here"
}
```

**Session Management**:
- Store the `token` from the login response
- Include it in subsequent requests as a cookie: `Cookie: admin_id=<token>`
- Sessions expire after inactivity (typically 5-10 minutes)

### Logout
**Endpoint**: `POST /cgi-bin-igd/netcore_set.cgi`

**Request**:
```json
{
  "method": "logout"
}
```

## Router Information

### Get System Info
**Endpoint**: `POST /cgi-bin-igd/netcore_get.cgi`

**Request**:
```json
{
  "method": "get_system_info"
}
```

**Response**:
```json
{
  "code": 0,
  "model": "WF2409E",
  "firmware": "V4.0.1.4296",
  "hardware": "V1.0",
  "uptime": 86400,
  "cpu_usage": 25,
  "ram_usage": 60,
  "temperature": 45
}
```

## Connected Devices

### Get LAN Clients
**Endpoint**: `POST /cgi-bin-igd/netcore_get.cgi`

**Request**:
```json
{
  "method": "get_lan_clients"
}
```

**Response**:
```json
{
  "code": 0,
  "clients": [
    {
      "mac": "AA:BB:CC:DD:EE:FF",
      "ip": "192.168.1.100",
      "name": "Device-Name",
      "type": "2.4G",
      "rssi": -65,
      "speed": 72,
      "online": true
    }
  ]
}
```

**Connection Types**:
- `2.4G`: 2.4GHz Wi-Fi
- `5G`: 5GHz Wi-Fi
- `LAN`: Ethernet connection

## MAC Filtering (Device Blocking)

### Get MAC Filter List
**Endpoint**: `POST /cgi-bin-igd/netcore_get.cgi`

**Request**:
```json
{
  "method": "get_mac_filter_list"
}
```

**Response**:
```json
{
  "code": 0,
  "mode": "blacklist",
  "list": [
    {
      "mac": "AA:BB:CC:DD:EE:FF",
      "action": "block",
      "comment": "Blocked device"
    }
  ]
}
```

### Add MAC Filter (Block Device)
**Endpoint**: `POST /cgi-bin-igd/netcore_set.cgi`

**Request**:
```json
{
  "method": "add_mac_filter",
  "mac": "AA:BB:CC:DD:EE:FF",
  "action": "block",
  "comment": "Optional comment"
}
```

**Response**:
```json
{
  "code": 0,
  "msg": "success"
}
```

### Remove MAC Filter (Unblock Device)
**Endpoint**: `POST /cgi-bin-igd/netcore_set.cgi`

**Request**:
```json
{
  "method": "remove_mac_filter",
  "mac": "AA:BB:CC:DD:EE:FF",
  "action": "allow"
}
```

## Wi-Fi Settings

### Get Wireless Settings
**Endpoint**: `POST /cgi-bin-igd/netcore_get.cgi`

**Request**:
```json
{
  "method": "get_wireless_settings"
}
```

**Response**:
```json
{
  "code": 0,
  "wifi_list": [
    {
      "ssid": "MyNetwork",
      "password": "********",
      "security": "WPA2-PSK",
      "channel": 6,
      "band": "2.4G",
      "enabled": true,
      "hidden": false
    }
  ]
}
```

### Set Wireless Settings
**Endpoint**: `POST /cgi-bin-igd/netcore_set.cgi`

**Request**:
```json
{
  "method": "set_wireless_settings",
  "band": "2.4G",
  "ssid": "NewNetworkName",
  "password": "NewPassword123",
  "security": "WPA2-PSK",
  "channel": 6,
  "hidden": false
}
```

## WAN Information

### Get WAN Info
**Endpoint**: `POST /cgi-bin-igd/netcore_get.cgi`

**Request**:
```json
{
  "method": "get_wan_info"
}
```

**Response**:
```json
{
  "code": 0,
  "wan_ip": "203.0.113.50",
  "dns1": "8.8.8.8",
  "dns2": "8.8.4.4",
  "status": "connected",
  "rx_bytes": 1234567890,
  "tx_bytes": 987654321
}
```

## Router Reboot

### Reboot Router
**Endpoint**: `POST /cgi-bin-igd/netcore_set.cgi`

**Request**:
```json
{
  "method": "reboot"
}
```

**Response**:
```json
{
  "code": 0,
  "msg": "Router will reboot in 5 seconds"
}
```

## Error Codes

| Code | Description |
|------|-------------|
| 0 | Success |
| 1 | General error |
| 2 | Authentication failed |
| 3 | Invalid parameters |
| 4 | Session expired |
| 5 | Permission denied |

## Verification Workflow

All configuration changes follow this strict verification process:

1. **Execute Command**: Send the configuration request to the router
2. **Check Response**: Verify the router returned `code: 0`
3. **Read State**: Query the router again to read the current state
4. **Compare**: Verify the actual state matches the requested change
5. **Report**: Only report success if verification passes

**Example - Block Device**:
```
1. Send: add_mac_filter with MAC "AA:BB:CC:DD:EE:FF"
2. Receive: {"code": 0}
3. Send: get_mac_filter_list
4. Receive: List contains "AA:BB:CC:DD:EE:FF" with action "block"
5. Report: SUCCESS (verified)
```

If step 4 fails (device not in list), the app reports FAILURE even though step 2 succeeded.

## Learn Mode

The Learn Mode interceptor captures all API traffic for analysis:
- **Captured**: HTTP method, URL, request body, response code, response body
- **Masked**: Passwords, tokens, session cookies (replaced with `***`)
- **Highlighted**: Requests containing MAC addresses or blocking parameters
- **Stored**: Local database for developer review

**Access**: Settings -> Developer Options -> Learn Mode

## Security Considerations

- **Local Network Only**: All API calls are restricted to local IP addresses
- **No Remote Access**: Router management ports are never exposed to the internet
- **Encrypted Storage**: Credentials are encrypted using Android Keystore (AES/GCM)
- **Session Management**: Sessions are automatically renewed when expired
- **No Logging**: Sensitive data is never logged in plain text

---

**Firmware Version**: WF2409E-V4.0.1.4296
**Last Updated**: December 27, 2026
