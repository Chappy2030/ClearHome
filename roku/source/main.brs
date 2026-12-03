' Clear Home for Roku: a picture-first home screen. It lists the TV's channels and inputs
' through the TV's own remote-control service (ECP) and opens them the same way.

sub Main()
    screen = CreateObject("roSGScreen")
    port = CreateObject("roMessagePort")
    screen.SetMessagePort(port)
    scene = screen.CreateScene("HomeScene")
    screen.Show()

    scene.ObserveField("launch", port)
    host = FindEcpHost()
    if host <> invalid then scene.iconHost = host
    scene.apps = LoadApps(host)

    while true
        msg = Wait(0, port)
        kind = Type(msg)
        if kind = "roSGScreenEvent"
            if msg.IsScreenClosed() then return
        else if kind = "roSGNodeEvent"
            if msg.GetField() = "launch" then LaunchApp(host, msg.GetData())
        end if
    end while
end sub

' The TV answers its remote-control service on port 8060. Try the TV itself first, then its
' network address (some TVs only answer there).
function EcpHosts() as object
    hosts = ["localhost", "127.0.0.1"]
    ips = CreateObject("roDeviceInfo").GetIPAddrs()
    for each name in ips
        hosts.Push(ips[name])
    end for
    return hosts
end function

function FindEcpHost() as dynamic
    for each host in EcpHosts()
        xfer = CreateObject("roUrlTransfer")
        xfer.SetUrl("http://" + host + ":8060/query/device-info")
        port = CreateObject("roMessagePort")
        xfer.SetMessagePort(port)
        if xfer.AsyncGetToString()
            msg = Wait(2000, port)
            if Type(msg) = "roUrlEvent" and msg.GetResponseCode() = 200 then return host
            xfer.AsyncCancel()
        end if
    end for
    return invalid
end function

' Every channel and input on the TV, in the TV's own order.
function LoadApps(host as dynamic) as object
    apps = []
    if host <> invalid
        xfer = CreateObject("roUrlTransfer")
        xfer.SetUrl("http://" + host + ":8060/query/apps")
        body = xfer.GetToString()
        xml = CreateObject("roXMLElement")
        if body <> "" and xml.Parse(body)
            for each e in xml.GetNamedElements("app")
                attrs = e.GetAttributes()
                id = attrs["id"]
                kind = attrs["type"]
                if id <> "dev" and (kind = "appl" or kind = "tvin")
                    apps.Push({ id: id, name: e.GetText(), kind: kind })
                end if
            end for
        end if
    end if
    if apps.Count() = 0 then apps = FallbackApps()
    return apps
end function

' Used only if the TV's remote-control service is switched off: well-known channels.
function FallbackApps() as object
    return [
        { id: "12", name: "Netflix", kind: "appl" }
        { id: "13", name: "Prime Video", kind: "appl" }
        { id: "291097", name: "Disney Plus", kind: "appl" }
        { id: "31440", name: "Paramount Plus", kind: "appl" }
        { id: "837", name: "YouTube", kind: "appl" }
        { id: "2285", name: "Hulu", kind: "appl" }
        { id: "593099", name: "Peacock TV", kind: "appl" }
        { id: "151908", name: "The Roku Channel", kind: "appl" }
    ]
end function

sub LaunchApp(host as dynamic, id as string)
    if id = "" then return
    if host <> invalid
        xfer = CreateObject("roUrlTransfer")
        xfer.SetUrl("http://" + host + ":8060/launch/" + xfer.Escape(id))
        code = xfer.PostFromString("")
        if code >= 200 and code < 300 then return
    end if
    if Left(id, 8) <> "tvinput."
        CreateObject("roAppManager").LaunchApp(id, "", {})
    end if
end sub
