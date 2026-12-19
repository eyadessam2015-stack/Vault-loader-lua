-- VaultLoader Starter Configuration Template
-- Safe sandboxed Lua script for configuration & verification

local app_name = "VaultLoader"
local version = "1.0.0"
local channel = "stable"
local max_retries = 3
local timeout_sec = 15

local function greet(user)
    return "Welcome to " .. app_name .. " v" .. version .. ", " .. user
end

print(greet("Member"))
print("Channel: " .. channel)
print("Retry budget: " .. (max_retries * timeout_sec) .. "s")

return "CONFIG_OK"
