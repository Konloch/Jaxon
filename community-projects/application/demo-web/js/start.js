(context) =>
{
	const rate = document.getElementById("rate");
	const fps = document.getElementById("fps");
	const time = document.getElementById("time");

	function update()
	{
		fps.textContent = rate.value + " FPS";
		time.textContent = context.exports.frameTime(rate.valueAsNumber).toFixed(2);
	}

	rate.addEventListener("input", update);
	update();
}
