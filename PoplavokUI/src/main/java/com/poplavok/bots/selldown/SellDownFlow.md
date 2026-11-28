```mermaid
---
title: "SellDown bot: sells levels as price falls, buys back at break-even"
---
flowchart
BEGIN([BEGIN])
END([END])
PLACE_BUY[["<b>PLACE_BUY</b><br/><i>exchange: break-even buy</i><br/>in: botStatePersister, exchange, timeStamper<br/>out: ordersStale<br/>inout: botState"]]
PLACE_BUY -->|"<b>buyPlaced:</b> <i>break-even</i><br/><i>buy placed</i> / <b>buyFailed:</b><br/><i>buy failed: orders stale</i>"| ON_EVENT
INIT[["<b>INIT</b><br/><i>initializes eventBus<br/>with inputs</i><br/>in: prices, commands, orders<br/>out: priceFuture, commandFuture, orderFuture"]]
BEGIN([BEGIN]) --> INIT
INIT -->|"<b>ON_EVENT:</b> <i>eventBus</i><br/><i>initialized</i>"| ON_EVENT
ORDERS_UPDATED[["<b>ORDERS_UPDATED</b><br/><i>applies order statuses</i><br/>in: botStatePersister, pendingOrderSnapshots, timeStamper<br/>out: ordersStale<br/>inout: botState"]]
ORDERS_UPDATED -->|"<b>PRICE_CHANGED:</b> <i>open</i><br/><i>orders tracked,</i><br/><i>'ordersStale' flag</i><br/><i>cleared</i>"| PRICE_CHANGED
ON_EVENT[["<b>ON_EVENT</b><br/><i>watches open orders,<br/>waits: command, price<br/>or order statuses</i><br/>in: botState, prices, commands, orders<br/>out: lastPrice, pendingCommands, pendingOrderSnapshots<br/>inout: priceFuture, commandFuture, orderFuture"]]
ON_EVENT -->|"<b>APPLY_COMMANDS:</b> <i>commands</i>"| APPLY_COMMANDS
ON_EVENT -->|"<b>PRICE_CHANGED:</b> <i>price</i>"| PRICE_CHANGED
ON_EVENT -->|"<b>ORDERS_UPDATED:</b><br/><i>order statuses</i>"| ORDERS_UPDATED
ON_EVENT -->|"<b>stop:</b> <i>Stop command</i><br/>/ <b>inputClosed:</b><br/><i>input closed</i>"| END([END])
PLACE_SELLS[["<b>PLACE_SELLS</b><br/><i>exchange: sell<br/>triggered levels</i><br/>in: botStatePersister, lastPrice, exchange, timeStamper<br/>out: ordersStale<br/>inout: botState"]]
PLACE_SELLS -->|"<b>sellsPlaced:</b> <i>sells</i><br/><i>placed</i> / <b>sellFailed:</b><br/><i>sell failed: orders</i><br/><i>stale</i>"| PRICE_CHANGED
APPLY_COMMANDS[["<b>APPLY_COMMANDS</b><br/><i>applies SetTrigger</i><br/>in: botStatePersister, pendingCommands, exchange, timeStamper<br/>out: ordersStale<br/>inout: botState"]]
APPLY_COMMANDS -->|"<b>PRICE_CHANGED:</b> <i>triggers</i><br/><i>set, open buy cancelled</i>"| PRICE_CHANGED
CANCEL_SELLS[["<b>CANCEL_SELLS</b><br/><i>exchange: cancel<br/>open sells</i><br/>in: botStatePersister, exchange, timeStamper<br/>out: ordersStale<br/>inout: botState"]]
CANCEL_SELLS -->|"<b>ON_EVENT:</b> <i>cancels</i><br/><i>requested</i>"| ON_EVENT
PRICE_CHANGED[["<b>PRICE_CHANGED</b><br/><i>pure: picks next action</i><br/>in: botState, lastPrice, ordersStale"]]
PRICE_CHANGED -->|"<b>FINISH:</b> <i>finished,</i><br/><i>no open orders</i>"| FINISH
PRICE_CHANGED -->|"<b>cancelOnFinish:</b><br/><i>finished, sells</i><br/><i>to cancel</i> /<br/><b>cancelForBreakEven:</b><br/><i>break-even due,</i><br/><i>sells to cancel</i>"| CANCEL_SELLS
PRICE_CHANGED -->|"<b>PLACE_BUY:</b> <i>break-even</i><br/><i>due, no sells open</i>"| PLACE_BUY
PRICE_CHANGED -->|"<b>PLACE_SELLS:</b> <i>PENDING</i><br/><i>levels triggered</i>"| PLACE_SELLS
PRICE_CHANGED -->|"<b>awaitCancels:</b> <i>cancels</i><br/><i>pending</i> /<br/><b>awaitOrderUpdate:</b> <i>orders</i><br/><i>may be stale</i> /<br/><b>awaitBuyBack:</b> <i>break-even</i><br/><i>buy open</i> / <b>awaitPrice:</b><br/><i>nothing triggered</i>"| ON_EVENT
FINISH[["<b>FINISH</b><br/><i>records FINISHED</i><br/>in: botStatePersister, timeStamper<br/>inout: botState"]]
FINISH -->|"<b>end:</b> <i>FINISHED recorded</i>"| END([END])
```